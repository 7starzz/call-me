package com.callme.app.data

import android.content.Context
import android.os.SystemClock
import com.callme.app.alerts.AlertController
import com.callme.app.crypto.RoomCrypto
import com.callme.app.data.local.ChatDatabase
import com.callme.app.data.local.ChatMessageEntity
import com.callme.app.data.prefs.SessionStore
import com.callme.app.domain.SummonStateMachine
import com.callme.app.model.ConnectionStatus
import com.callme.app.model.MessageKind
import com.callme.app.model.PeerInfo
import com.callme.app.model.UserSession
import com.callme.app.network.ChatPacket
import com.callme.app.network.MqttTopics
import com.callme.app.network.PresencePacket
import com.callme.app.network.RetainedCooldownState
import com.callme.app.network.SummonPacket
import com.callme.app.network.SyncRequestPacket
import com.callme.app.network.SyncResponsePacket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.eclipse.paho.client.mqttv3.IMqttActionListener
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken
import org.eclipse.paho.client.mqttv3.IMqttToken
import org.eclipse.paho.client.mqttv3.MqttAsyncClient
import org.eclipse.paho.client.mqttv3.MqttCallbackExtended
import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.eclipse.paho.client.mqttv3.MqttMessage
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.spec.SecretKeySpec
import kotlin.random.Random

class CallMeRepository(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }

    val sessionStore = SessionStore(appContext)
    private val chatDao = ChatDatabase.getInstance(appContext).chatDao()
    val alertController = AlertController(appContext)
    private val summonMachine = SummonStateMachine()

    private val _session = MutableStateFlow<UserSession?>(sessionStore.loadSession())
    val session: StateFlow<UserSession?> = _session.asStateFlow()

    private val _connectionStatus = MutableStateFlow(ConnectionStatus.DISCONNECTED)
    val connectionStatus: StateFlow<ConnectionStatus> = _connectionStatus.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _messages = MutableStateFlow<List<ChatMessageEntity>>(emptyList())
    val messages: StateFlow<List<ChatMessageEntity>> = _messages.asStateFlow()

    private val peerMap = ConcurrentHashMap<String, PeerInfo>()
    private val _peers = MutableStateFlow<List<PeerInfo>>(emptyList())
    val peers: StateFlow<List<PeerInfo>> = _peers.asStateFlow()

    private val _summonSnapshot = MutableStateFlow(
        summonMachine.snapshot("", SystemClock.elapsedRealtime())
    )
    val summonSnapshot: StateFlow<SummonStateMachine.SummonSnapshot> = _summonSnapshot.asStateFlow()

    @Volatile
    var isAppInForeground: Boolean = false

    private var mqttClient: MqttAsyncClient? = null
    private var currentRoomId: String? = null
    private var currentAesKey: SecretKeySpec? = null
    private var currentTopics: MqttTopics? = null
    private var dbObserverJob: Job? = null
    private var heartbeatJob: Job? = null
    private var tickerJob: Job? = null
    private var connectAttemptJob: Job? = null

    init {
        startTickerLoop()
        _session.value?.let { existing ->
            observeRoomMessages(RoomCrypto.deriveRoomId(existing.roomPassphrase))
        }
    }

    fun login(session: UserSession) {
        sessionStore.saveSession(session)
        _session.value = session
        _lastError.value = null
        summonMachine.reset()
        refreshSnapshot()
        peerMap.clear()
        _peers.value = emptyList()
        observeRoomMessages(RoomCrypto.deriveRoomId(session.roomPassphrase))
        connectIfLoggedIn()
    }

    fun logout() {
        disconnectMqtt(publishOffline = true)
        sessionStore.logout()
        _session.value = null
        _messages.value = emptyList()
        peerMap.clear()
        _peers.value = emptyList()
        summonMachine.reset()
        alertController.stopSummonAlert()
        refreshSnapshot()
        dbObserverJob?.cancel()
    }

    fun setSoundEnabled(enabled: Boolean) {
        sessionStore.setSoundEnabled(enabled)
        _session.value = _session.value?.copy(soundEnabled = enabled)
    }

    fun connectIfLoggedIn() {
        val activeSession = _session.value ?: return
        connectAttemptJob?.cancel()
        connectAttemptJob = scope.launch {
            connectInternal(activeSession)
        }
    }

    fun disconnectMqtt(publishOffline: Boolean = false) {
        heartbeatJob?.cancel()
        connectAttemptJob?.cancel()
        val client = mqttClient
        val activeSession = _session.value
        val topics = currentTopics
        val key = currentAesKey
        mqttClient = null

        if (client != null) {
            scope.launch {
                try {
                    if (publishOffline && client.isConnected && activeSession != null && topics != null && key != null) {
                        publishPresence(client, activeSession, topics, key, online = false)
                    }
                    if (client.isConnected) {
                        client.disconnect().waitForCompletion(2_000)
                    }
                    client.close()
                } catch (_: Exception) {
                }
            }
        }
        _connectionStatus.value = ConnectionStatus.DISCONNECTED
    }

    private fun observeRoomMessages(roomId: String) {
        dbObserverJob?.cancel()
        dbObserverJob = scope.launch {
            chatDao.observeMessages(roomId).collectLatest { list ->
                _messages.value = list
            }
        }
    }

    private fun connectInternal(activeSession: UserSession) {
        val existingClient = mqttClient
        if (existingClient != null && existingClient.isConnected && currentRoomId == RoomCrypto.deriveRoomId(activeSession.roomPassphrase)) {
            return
        }
        disconnectMqtt(publishOffline = false)

        val roomId = RoomCrypto.deriveRoomId(activeSession.roomPassphrase)
        val aesKey = RoomCrypto.deriveAesKey(activeSession.roomPassphrase)
        val topics = MqttTopics(roomId)
        currentRoomId = roomId
        currentAesKey = aesKey
        currentTopics = topics

        // Seed self in peer list immediately
        peerMap[activeSession.deviceId] = PeerInfo(
            deviceId = activeSession.deviceId,
            nickname = activeSession.nickname,
            avatarColorIndex = activeSession.avatarColorIndex,
            online = true,
            lastSeenMs = System.currentTimeMillis()
        )
        publishPeerList()

        _connectionStatus.value = ConnectionStatus.CONNECTING
        _lastError.value = null

        val clientId = "callme_${activeSession.deviceId.take(12)}_${UUID.randomUUID().toString().take(6)}"
        try {
            val client = MqttAsyncClient(activeSession.brokerUrl, clientId, MemoryPersistence())
            mqttClient = client

            client.setCallback(object : MqttCallbackExtended {
                override fun connectComplete(reconnect: Boolean, serverURI: String?) {
                    _connectionStatus.value = ConnectionStatus.CONNECTED
                    _lastError.value = null
                    subscribeAndAnnounce(client, activeSession, topics, aesKey, roomId)
                }

                override fun connectionLost(cause: Throwable?) {
                    if (mqttClient === client) {
                        _connectionStatus.value = ConnectionStatus.RECONNECTING
                    }
                }

                override fun messageArrived(topic: String, message: MqttMessage) {
                    handleIncomingMessage(
                        topic = topic,
                        message = message,
                        activeSession = activeSession,
                        topics = topics,
                        aesKey = aesKey,
                        roomId = roomId
                    )
                }

                override fun deliveryComplete(token: IMqttDeliveryToken?) = Unit
            })

            val options = MqttConnectOptions().apply {
                isCleanSession = true
                isAutomaticReconnect = true
                connectionTimeout = 12
                keepAliveInterval = 25
                val lwtPayload = json.encodeToString(
                    PresencePacket(
                        deviceId = activeSession.deviceId,
                        nickname = activeSession.nickname,
                        avatarColor = activeSession.avatarColorIndex,
                        online = false,
                        lastSeenMs = System.currentTimeMillis()
                    )
                )
                val encryptedLwt = RoomCrypto.encrypt(lwtPayload, aesKey)
                setWill(topics.presence(activeSession.deviceId), encryptedLwt.toByteArray(StandardCharsets.UTF_8), 1, true)
            }

            client.connect(options, null, object : IMqttActionListener {
                override fun onSuccess(asyncActionToken: IMqttToken?) {
                    _connectionStatus.value = ConnectionStatus.CONNECTED
                    _lastError.value = null
                }

                override fun onFailure(asyncActionToken: IMqttToken?, exception: Throwable?) {
                    if (mqttClient === client) {
                        _connectionStatus.value = ConnectionStatus.ERROR
                        _lastError.value = exception?.localizedMessage ?: "连接失败，请检查网络或服务器地址"
                    }
                }
            })
        } catch (e: Exception) {
            _connectionStatus.value = ConnectionStatus.ERROR
            _lastError.value = e.localizedMessage ?: "MQTT 初始化失败"
        }
    }

    private fun subscribeAndAnnounce(
        client: MqttAsyncClient,
        activeSession: UserSession,
        topics: MqttTopics,
        aesKey: SecretKeySpec,
        roomId: String
    ) {
        scope.launch {
            try {
                val subs = topics.allSubscriptions + topics.syncRes(activeSession.deviceId)
                val qos = IntArray(subs.size) { 1 }
                client.subscribe(subs, qos).waitForCompletion(5_000)

                publishPresence(client, activeSession, topics, aesKey, online = true)

                val latestTs = chatDao.getLatestTimestamp(roomId) ?: 0L
                val syncReq = SyncRequestPacket(
                    requestId = UUID.randomUUID().toString(),
                    requesterId = activeSession.deviceId,
                    sinceTimestamp = latestTs
                )
                publishEncrypted(client, topics.syncReq, json.encodeToString(syncReq), aesKey, qos = 1, retained = false)

                startHeartbeat(client, activeSession, topics, aesKey)
            } catch (e: Exception) {
                _lastError.value = e.localizedMessage
            }
        }
    }

    private fun startHeartbeat(
        client: MqttAsyncClient,
        activeSession: UserSession,
        topics: MqttTopics,
        aesKey: SecretKeySpec
    ) {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (isActive && mqttClient === client) {
                delay(30_000L)
                if (client.isConnected) {
                    publishPresence(client, activeSession, topics, aesKey, online = true)
                }
                publishPeerList()
            }
        }
    }

    private fun handleIncomingMessage(
        topic: String,
        message: MqttMessage,
        activeSession: UserSession,
        topics: MqttTopics,
        aesKey: SecretKeySpec,
        roomId: String
    ) {
        val raw = String(message.payload, StandardCharsets.UTF_8)
        val decrypted = RoomCrypto.decrypt(raw, aesKey) ?: return

        scope.launch {
            when {
                topic == topics.chat -> {
                    val packet = runCatching { json.decodeFromString<ChatPacket>(decrypted) }.getOrNull() ?: return@launch
                    val entity = packet.toEntity(roomId)
                    chatDao.insertIgnore(entity)
                    if (!isAppInForeground && packet.senderId != activeSession.deviceId && packet.kind == MessageKind.CHAT.name) {
                        alertController.showChatNotification(packet.senderName, packet.text)
                    }
                }

                topic == topics.summon -> {
                    if (message.isRetained) return@launch
                    val packet = runCatching { json.decodeFromString<SummonPacket>(decrypted) }.getOrNull() ?: return@launch
                    handleSummonPacket(packet, activeSession, roomId)
                }

                topic == topics.state -> {
                    val state = runCatching { json.decodeFromString<RetainedCooldownState>(decrypted) }.getOrNull() ?: return@launch
                    val remaining = state.cooldownEndsAtEpochMs - System.currentTimeMillis()
                    if (remaining > 0L) {
                        summonMachine.restoreRetainedCooldown(
                            cooldownRemainingMs = remaining,
                            ackByName = state.ackByName,
                            nowMs = SystemClock.elapsedRealtime()
                        )
                        refreshSnapshot()
                    }
                }

                topic.startsWith("callme/v1/$roomId/presence/") -> {
                    val presence = runCatching { json.decodeFromString<PresencePacket>(decrypted) }.getOrNull() ?: return@launch
                    peerMap[presence.deviceId] = PeerInfo(
                        deviceId = presence.deviceId,
                        nickname = presence.nickname,
                        avatarColorIndex = presence.avatarColor,
                        online = presence.online,
                        lastSeenMs = presence.lastSeenMs
                    )
                    publishPeerList()
                }

                topic == topics.syncReq -> {
                    val req = runCatching { json.decodeFromString<SyncRequestPacket>(decrypted) }.getOrNull() ?: return@launch
                    if (req.requesterId == activeSession.deviceId) return@launch
                    delay(Random.nextLong(80L, 350L))
                    val missed = chatDao.getRecentMessagesSinceDesc(roomId, req.sinceTimestamp, limit = 50).reversed()
                    if (missed.isNotEmpty()) {
                        val res = SyncResponsePacket(
                            requestId = req.requestId,
                            responderId = activeSession.deviceId,
                            messages = missed.map { it.toPacket() }
                        )
                        mqttClient?.let { client ->
                            if (client.isConnected) {
                                publishEncrypted(
                                    client,
                                    topics.syncRes(req.requesterId),
                                    json.encodeToString(res),
                                    aesKey,
                                    qos = 1,
                                    retained = false
                                )
                            }
                        }
                    }
                }

                topic == topics.syncRes(activeSession.deviceId) -> {
                    val res = runCatching { json.decodeFromString<SyncResponsePacket>(decrypted) }.getOrNull() ?: return@launch
                    val entities = res.messages.map { it.toEntity(roomId) }
                    chatDao.insertAllIgnore(entities)
                }
            }
        }
    }

    private suspend fun handleSummonPacket(
        packet: SummonPacket,
        activeSession: UserSession,
        roomId: String
    ) {
        val nowElapsed = SystemClock.elapsedRealtime()
        when (packet.type) {
            "SUMMON" -> {
                val accepted = summonMachine.onSummonReceived(
                    eventId = packet.eventId,
                    initiatorId = packet.senderId,
                    initiatorName = packet.senderName,
                    nowMs = nowElapsed
                )
                refreshSnapshot()
                if (accepted) {
                    chatDao.insertIgnore(
                        ChatMessageEntity(
                            msgId = "sys_summon_${packet.eventId}",
                            roomId = roomId,
                            senderId = packet.senderId,
                            senderName = packet.senderName,
                            avatarColor = 0,
                            text = "${packet.senderName} 发起了摇人",
                            kind = MessageKind.SYSTEM_SUMMON.name,
                            timestamp = packet.timestamp
                        )
                    )
                    if (packet.senderId != activeSession.deviceId) {
                        alertController.triggerSummonAlert(
                            initiatorName = packet.senderName,
                            playSound = activeSession.soundEnabled
                        )
                    }
                }
            }

            "ACK" -> {
                val result = summonMachine.onAckReceived(
                    eventId = packet.eventId,
                    ackUserId = packet.senderId,
                    ackUserName = packet.senderName,
                    myDeviceId = activeSession.deviceId,
                    nowMs = nowElapsed
                )
                refreshSnapshot()
                if (result.accepted) {
                    chatDao.insertIgnore(
                        ChatMessageEntity(
                            msgId = "sys_ack_${packet.eventId}_${packet.senderId}",
                            roomId = roomId,
                            senderId = packet.senderId,
                            senderName = packet.senderName,
                            avatarColor = 0,
                            text = "${packet.senderName} 已收到",
                            kind = MessageKind.SYSTEM_ACK.name,
                            timestamp = packet.timestamp
                        )
                    )
                }
                if (result.shouldStopLocalVibration) {
                    alertController.stopSummonAlert()
                }
            }
        }
    }

    fun sendChatMessage(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val activeSession = _session.value ?: return
        val roomId = currentRoomId ?: return
        val topics = currentTopics ?: return
        val aesKey = currentAesKey ?: return
        val client = mqttClient ?: return

        val packet = ChatPacket(
            msgId = UUID.randomUUID().toString(),
            senderId = activeSession.deviceId,
            senderName = activeSession.nickname,
            avatarColor = activeSession.avatarColorIndex,
            text = trimmed,
            kind = MessageKind.CHAT.name,
            timestamp = System.currentTimeMillis()
        )
        scope.launch {
            chatDao.insertIgnore(packet.toEntity(roomId))
            if (client.isConnected) {
                publishEncrypted(client, topics.chat, json.encodeToString(packet), aesKey, qos = 1, retained = false)
            }
        }
    }

    fun sendSummon(): Boolean {
        val activeSession = _session.value ?: return false
        val roomId = currentRoomId ?: return false
        val topics = currentTopics ?: return false
        val aesKey = currentAesKey ?: return false
        val client = mqttClient
        if (client == null || !client.isConnected) {
            _lastError.value = "当前未连接到群组，请稍后重试"
            return false
        }

        val nowElapsed = SystemClock.elapsedRealtime()
        if (!summonMachine.snapshot(activeSession.deviceId, nowElapsed).canSummon) {
            return false
        }

        val eventId = UUID.randomUUID().toString()
        val nowEpoch = System.currentTimeMillis()
        val accepted = summonMachine.onSummonReceived(
            eventId = eventId,
            initiatorId = activeSession.deviceId,
            initiatorName = activeSession.nickname,
            nowMs = nowElapsed
        )
        if (!accepted) return false
        refreshSnapshot()

        val packet = SummonPacket(
            type = "SUMMON",
            eventId = eventId,
            senderId = activeSession.deviceId,
            senderName = activeSession.nickname,
            timestamp = nowEpoch
        )
        scope.launch {
            chatDao.insertIgnore(
                ChatMessageEntity(
                    msgId = "sys_summon_$eventId",
                    roomId = roomId,
                    senderId = activeSession.deviceId,
                    senderName = activeSession.nickname,
                    avatarColor = activeSession.avatarColorIndex,
                    text = "${activeSession.nickname} 发起了摇人",
                    kind = MessageKind.SYSTEM_SUMMON.name,
                    timestamp = nowEpoch
                )
            )
            publishEncrypted(client, topics.summon, json.encodeToString(packet), aesKey, qos = 1, retained = false)
        }
        return true
    }

    fun sendAck(): Boolean {
        val activeSession = _session.value ?: return false
        val roomId = currentRoomId ?: return false
        val topics = currentTopics ?: return false
        val aesKey = currentAesKey ?: return false

        val nowElapsed = SystemClock.elapsedRealtime()
        val snap = summonMachine.snapshot(activeSession.deviceId, nowElapsed)
        val eventId = snap.activeEventId ?: return false
        if (!snap.canAck) return false

        val result = summonMachine.onAckReceived(
            eventId = eventId,
            ackUserId = activeSession.deviceId,
            ackUserName = activeSession.nickname,
            myDeviceId = activeSession.deviceId,
            nowMs = nowElapsed
        )
        alertController.stopSummonAlert()
        refreshSnapshot()

        if (!result.accepted) return false

        val nowEpoch = System.currentTimeMillis()
        val packet = SummonPacket(
            type = "ACK",
            eventId = eventId,
            senderId = activeSession.deviceId,
            senderName = activeSession.nickname,
            timestamp = nowEpoch
        )
        scope.launch {
            chatDao.insertIgnore(
                ChatMessageEntity(
                    msgId = "sys_ack_${eventId}_${activeSession.deviceId}",
                    roomId = roomId,
                    senderId = activeSession.deviceId,
                    senderName = activeSession.nickname,
                    avatarColor = activeSession.avatarColorIndex,
                    text = "${activeSession.nickname} 已收到",
                    kind = MessageKind.SYSTEM_ACK.name,
                    timestamp = nowEpoch
                )
            )
            mqttClient?.let { client ->
                if (client.isConnected) {
                    publishEncrypted(client, topics.summon, json.encodeToString(packet), aesKey, qos = 1, retained = false)
                    if (result.triggeredCooldown) {
                        val retainedState = RetainedCooldownState(
                            eventId = eventId,
                            ackByName = activeSession.nickname,
                            cooldownEndsAtEpochMs = nowEpoch + SummonStateMachine.COOLDOWN_DURATION_MS
                        )
                        publishEncrypted(
                            client,
                            topics.state,
                            json.encodeToString(retainedState),
                            aesKey,
                            qos = 1,
                            retained = true
                        )
                    }
                }
            }
        }
        return true
    }

    private fun startTickerLoop() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            var wasVibrating = false
            while (isActive) {
                val activeSession = _session.value
                val deviceId = activeSession?.deviceId ?: ""
                val snap = summonMachine.snapshot(deviceId, SystemClock.elapsedRealtime())
                _summonSnapshot.value = snap

                if (wasVibrating && !snap.shouldVibrate) {
                    alertController.stopSummonAlert()
                }
                wasVibrating = snap.shouldVibrate

                delay(if (snap.isInActiveWindow || snap.isInCooldown) 250L else 1000L)
            }
        }
    }

    private fun refreshSnapshot() {
        val deviceId = _session.value?.deviceId ?: ""
        _summonSnapshot.value = summonMachine.snapshot(deviceId, SystemClock.elapsedRealtime())
    }

    private fun publishPresence(
        client: MqttAsyncClient,
        activeSession: UserSession,
        topics: MqttTopics,
        aesKey: SecretKeySpec,
        online: Boolean
    ) {
        val packet = PresencePacket(
            deviceId = activeSession.deviceId,
            nickname = activeSession.nickname,
            avatarColor = activeSession.avatarColorIndex,
            online = online,
            lastSeenMs = System.currentTimeMillis()
        )
        publishEncrypted(
            client,
            topics.presence(activeSession.deviceId),
            json.encodeToString(packet),
            aesKey,
            qos = 1,
            retained = true
        )
    }

    private fun publishEncrypted(
        client: MqttAsyncClient,
        topic: String,
        plaintext: String,
        aesKey: SecretKeySpec,
        qos: Int,
        retained: Boolean
    ) {
        try {
            val encrypted = RoomCrypto.encrypt(plaintext, aesKey)
            val msg = MqttMessage(encrypted.toByteArray(StandardCharsets.UTF_8)).apply {
                this.qos = qos
                isRetained = retained
            }
            client.publish(topic, msg)
        } catch (_: Exception) {
        }
    }

    private fun publishPeerList() {
        val now = System.currentTimeMillis()
        val selfId = _session.value?.deviceId
        val normalized = peerMap.values.map { peer ->
            val stale = peer.deviceId != selfId && (now - peer.lastSeenMs) > 95_000L
            if (stale && peer.online) peer.copy(online = false) else peer
        }.sortedWith(compareByDescending<PeerInfo> { it.online }.thenBy { it.nickname })
        _peers.value = normalized
    }

    private fun ChatPacket.toEntity(roomId: String) = ChatMessageEntity(
        msgId = msgId,
        roomId = roomId,
        senderId = senderId,
        senderName = senderName,
        avatarColor = avatarColor,
        text = text,
        kind = kind,
        timestamp = timestamp
    )

    private fun ChatMessageEntity.toPacket() = ChatPacket(
        msgId = msgId,
        senderId = senderId,
        senderName = senderName,
        avatarColor = avatarColor,
        text = text,
        kind = kind,
        timestamp = timestamp
    )
}
