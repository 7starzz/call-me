package com.callme.app.model

data class UserSession(
    val roomPassphrase: String,
    val nickname: String,
    val avatarColorIndex: Int,
    val deviceId: String,
    val brokerUrl: String = DEFAULT_BROKER_URL,
    val soundEnabled: Boolean = true
) {
    companion object {
        const val DEFAULT_BROKER_URL = "ssl://broker.emqx.io:8883"
        const val FALLBACK_TCP_BROKER_URL = "tcp://broker.emqx.io:1883"
    }
}

data class PeerInfo(
    val deviceId: String,
    val nickname: String,
    val avatarColorIndex: Int,
    val online: Boolean,
    val lastSeenMs: Long
)

enum class MessageKind {
    CHAT,
    SYSTEM_SUMMON,
    SYSTEM_ACK
}

enum class ConnectionStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    ERROR
}
