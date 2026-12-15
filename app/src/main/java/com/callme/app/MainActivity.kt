package com.callme.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.callme.app.alerts.AlertController
import com.callme.app.service.CallMeForegroundService
import com.callme.app.ui.LoginScreen
import com.callme.app.ui.MainScreen
import com.callme.app.ui.theme.CallMeTheme

class MainActivity : ComponentActivity() {

    private val repository by lazy { (application as CallMeApplication).repository }
    private var requestedTabFromIntent by mutableIntStateOf(-1)
    private var intentSwitchSeq by mutableIntStateOf(0)

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Foreground service works even if user denies notifications, though alerts are best with permission granted
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIntentTab(intent)
        requestNotificationPermissionIfNeeded()

        setContent {
            CallMeTheme {
                val session by repository.session.collectAsStateWithLifecycle()
                val connectionStatus by repository.connectionStatus.collectAsStateWithLifecycle()
                val lastError by repository.lastError.collectAsStateWithLifecycle()
                val messages by repository.messages.collectAsStateWithLifecycle()
                val peers by repository.peers.collectAsStateWithLifecycle()
                val summonSnapshot by repository.summonSnapshot.collectAsStateWithLifecycle()

                var selectedTab by rememberSaveable { mutableIntStateOf(0) }

                LaunchedEffect(intentSwitchSeq) {
                    if (requestedTabFromIntent in 0..1) {
                        selectedTab = requestedTabFromIntent
                    }
                }

                LaunchedEffect(session) {
                    if (session != null) {
                        CallMeForegroundService.start(this@MainActivity)
                    }
                }

                val activeSession = session
                if (activeSession == null) {
                    LoginScreen(
                        draft = repository.sessionStore.loadLastFormDraft(),
                        deviceId = repository.sessionStore.getOrCreateDeviceId(),
                        onLogin = { newSession ->
                            repository.login(newSession)
                        }
                    )
                } else {
                    MainScreen(
                        session = activeSession,
                        selectedTab = selectedTab,
                        onSelectTab = { selectedTab = it },
                        connectionStatus = connectionStatus,
                        lastError = lastError,
                        messages = messages,
                        peers = peers,
                        summonSnapshot = summonSnapshot,
                        onSendMessage = { text -> repository.sendChatMessage(text) },
                        onSummonClick = { repository.sendSummon() },
                        onAckClick = { repository.sendAck() },
                        onToggleSound = { enabled -> repository.setSoundEnabled(enabled) },
                        onReconnect = { repository.connectIfLoggedIn(forceReconnect = true) },
                        onLogout = {
                            repository.logout()
                            CallMeForegroundService.stop(this@MainActivity)
                            selectedTab = 0
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntentTab(intent)
    }

    override fun onResume() {
        super.onResume()
        repository.isAppInForeground = true
    }

    override fun onPause() {
        repository.isAppInForeground = false
        super.onPause()
    }

    private fun handleIntentTab(intent: Intent?) {
        val tab = intent?.getIntExtra(AlertController.EXTRA_TARGET_TAB, -1) ?: -1
        if (tab in 0..1) {
            requestedTabFromIntent = tab
            intentSwitchSeq++
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
