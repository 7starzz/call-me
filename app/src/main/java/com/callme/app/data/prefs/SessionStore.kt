package com.callme.app.data.prefs

import android.content.Context
import com.callme.app.model.UserSession
import java.util.UUID

class SessionStore(context: Context) {
    private val prefs = context.getSharedPreferences("callme_session", Context.MODE_PRIVATE)

    fun getOrCreateDeviceId(): String {
        val existing = prefs.getString(KEY_DEVICE_ID, null)
        if (!existing.isNullOrBlank()) return existing
        val created = UUID.randomUUID().toString()
        prefs.edit().putString(KEY_DEVICE_ID, created).apply()
        return created
    }

    fun loadSession(): UserSession? {
        val loggedIn = prefs.getBoolean(KEY_LOGGED_IN, false)
        if (!loggedIn) return null
        val passphrase = prefs.getString(KEY_PASSPHRASE, null) ?: return null
        val nickname = prefs.getString(KEY_NICKNAME, null) ?: return null
        if (passphrase.isBlank() || nickname.isBlank()) return null
        return UserSession(
            roomPassphrase = passphrase,
            nickname = nickname,
            avatarColorIndex = prefs.getInt(KEY_AVATAR_COLOR, 0),
            deviceId = getOrCreateDeviceId(),
            brokerUrl = prefs.getString(KEY_BROKER_URL, UserSession.DEFAULT_BROKER_URL)
                ?: UserSession.DEFAULT_BROKER_URL,
            soundEnabled = prefs.getBoolean(KEY_SOUND_ENABLED, true)
        )
    }

    fun loadLastFormDraft(): UserSession? {
        val passphrase = prefs.getString(KEY_PASSPHRASE, "") ?: ""
        val nickname = prefs.getString(KEY_NICKNAME, "") ?: ""
        return UserSession(
            roomPassphrase = passphrase,
            nickname = nickname,
            avatarColorIndex = prefs.getInt(KEY_AVATAR_COLOR, 0),
            deviceId = getOrCreateDeviceId(),
            brokerUrl = prefs.getString(KEY_BROKER_URL, UserSession.DEFAULT_BROKER_URL)
                ?: UserSession.DEFAULT_BROKER_URL,
            soundEnabled = prefs.getBoolean(KEY_SOUND_ENABLED, true)
        )
    }

    fun saveSession(session: UserSession) {
        prefs.edit()
            .putBoolean(KEY_LOGGED_IN, true)
            .putString(KEY_PASSPHRASE, session.roomPassphrase)
            .putString(KEY_NICKNAME, session.nickname)
            .putInt(KEY_AVATAR_COLOR, session.avatarColorIndex)
            .putString(KEY_BROKER_URL, session.brokerUrl)
            .putBoolean(KEY_SOUND_ENABLED, session.soundEnabled)
            .apply()
    }

    fun setSoundEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SOUND_ENABLED, enabled).apply()
    }

    fun logout() {
        prefs.edit().putBoolean(KEY_LOGGED_IN, false).apply()
    }

    companion object {
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_LOGGED_IN = "logged_in"
        private const val KEY_PASSPHRASE = "room_passphrase"
        private const val KEY_NICKNAME = "nickname"
        private const val KEY_AVATAR_COLOR = "avatar_color"
        private const val KEY_BROKER_URL = "broker_url"
        private const val KEY_SOUND_ENABLED = "sound_enabled"
    }
}
