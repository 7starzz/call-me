package com.callme.app.network

import com.callme.app.crypto.RoomCrypto
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class ProtocolSerializationTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `all encrypted protocol packets roundtrip cleanly`() {
        val key = RoomCrypto.deriveAesKey("TestRoom-99")

        val chat = ChatPacket(
            msgId = "m1",
            senderId = "dev1",
            senderName = "小明",
            avatarColor = 2,
            text = "集合啦！",
            timestamp = 1700000000000L
        )
        val decodedChat = json.decodeFromString<ChatPacket>(
            RoomCrypto.decrypt(RoomCrypto.encrypt(json.encodeToString(chat), key), key)!!
        )
        assertEquals(chat, decodedChat)

        val summon = SummonPacket(
            type = "SUMMON",
            eventId = "ev1",
            senderId = "dev1",
            senderName = "小明",
            timestamp = 1700000001000L
        )
        val decodedSummon = json.decodeFromString<SummonPacket>(
            RoomCrypto.decrypt(RoomCrypto.encrypt(json.encodeToString(summon), key), key)!!
        )
        assertEquals(summon, decodedSummon)

        val retained = RetainedCooldownState(
            eventId = "ev1",
            ackByName = "小红",
            cooldownEndsAtEpochMs = 1700000065000L
        )
        val decodedRetained = json.decodeFromString<RetainedCooldownState>(
            RoomCrypto.decrypt(RoomCrypto.encrypt(json.encodeToString(retained), key), key)!!
        )
        assertEquals(retained, decodedRetained)

        val presence = PresencePacket(
            deviceId = "dev1",
            nickname = "小明",
            avatarColor = 2,
            online = true,
            lastSeenMs = 1700000002000L
        )
        val decodedPresence = json.decodeFromString<PresencePacket>(
            RoomCrypto.decrypt(RoomCrypto.encrypt(json.encodeToString(presence), key), key)!!
        )
        assertEquals(presence, decodedPresence)

        val syncRes = SyncResponsePacket(
            requestId = "req1",
            responderId = "dev2",
            messages = listOf(chat)
        )
        val decodedSyncRes = json.decodeFromString<SyncResponsePacket>(
            RoomCrypto.decrypt(RoomCrypto.encrypt(json.encodeToString(syncRes), key), key)!!
        )
        assertEquals(syncRes, decodedSyncRes)
        assertNotNull(MqttTopics(RoomCrypto.deriveRoomId("TestRoom-99")).allSubscriptions)
    }
}
