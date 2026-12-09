package com.callme.app.network

import kotlinx.serialization.Serializable

@Serializable
data class ChatPacket(
    val msgId: String,
    val senderId: String,
    val senderName: String,
    val avatarColor: Int,
    val text: String,
    val kind: String = "CHAT",
    val timestamp: Long
)

@Serializable
data class SummonPacket(
    val type: String, // "SUMMON" or "ACK"
    val eventId: String,
    val senderId: String,
    val senderName: String,
    val timestamp: Long
)

@Serializable
data class RetainedCooldownState(
    val eventId: String,
    val ackByName: String,
    val cooldownEndsAtEpochMs: Long
)

@Serializable
data class PresencePacket(
    val deviceId: String,
    val nickname: String,
    val avatarColor: Int,
    val online: Boolean,
    val lastSeenMs: Long
)

@Serializable
data class SyncRequestPacket(
    val requestId: String,
    val requesterId: String,
    val sinceTimestamp: Long
)

@Serializable
data class SyncResponsePacket(
    val requestId: String,
    val responderId: String,
    val messages: List<ChatPacket>
)

class MqttTopics(roomId: String) {
    private val prefix = "callme/v1/$roomId"
    val chat = "$prefix/chat"
    val summon = "$prefix/summon"
    val state = "$prefix/state"
    val presenceWildcard = "$prefix/presence/+"
    val syncReq = "$prefix/sync/req"
    fun presence(deviceId: String) = "$prefix/presence/$deviceId"
    fun syncRes(deviceId: String) = "$prefix/sync/res/$deviceId"
    val allSubscriptions: Array<String> = arrayOf(chat, summon, state, presenceWildcard, syncReq)
}
