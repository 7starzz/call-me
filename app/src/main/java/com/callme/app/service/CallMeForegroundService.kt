package com.callme.app.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.callme.app.CallMeApplication
import com.callme.app.MainActivity
import com.callme.app.R
import com.callme.app.alerts.AlertController
import com.callme.app.model.ConnectionStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class CallMeForegroundService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var statusObserverJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val repo = (application as CallMeApplication).repository
        repo.alertController.ensureChannels()
        startAsForeground(buildStatusNotification("正在连接群组..."))

        statusObserverJob = scope.launch {
            repo.connectionStatus.collectLatest { status ->
                val text = when (status) {
                    ConnectionStatus.CONNECTED -> "群组已连接 · 实时接收聊天与摇人"
                    ConnectionStatus.CONNECTING -> "正在连接群组..."
                    ConnectionStatus.RECONNECTING -> "网络波动，正在重连..."
                    ConnectionStatus.ERROR -> "连接异常，点击进入应用重试"
                    ConnectionStatus.DISCONNECTED -> "已断开连接"
                }
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
                nm.notify(AlertController.NOTIFICATION_KEEPALIVE_ID, buildStatusNotification(text))
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val repo = (application as CallMeApplication).repository
        when (intent?.action) {
            ACTION_ACK_SUMMON -> {
                repo.sendAck()
            }
            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                if (repo.session.value == null) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    return START_NOT_STICKY
                }
                repo.connectIfLoggedIn()
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        statusObserverJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    private fun startAsForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                AlertController.NOTIFICATION_KEEPALIVE_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING
            )
        } else {
            startForeground(AlertController.NOTIFICATION_KEEPALIVE_ID, notification)
        }
    }

    private fun buildStatusNotification(statusText: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingOpen = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, AlertController.CHANNEL_KEEPALIVE)
            .setSmallIcon(R.drawable.ic_stat_callme)
            .setContentTitle("Call Me 在线保活中")
            .setContentText(statusText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pendingOpen)
            .build()
    }

    companion object {
        const val ACTION_START = "com.callme.app.action.START"
        const val ACTION_STOP = "com.callme.app.action.STOP"
        const val ACTION_ACK_SUMMON = "com.callme.app.action.ACK_SUMMON"

        fun start(context: Context) {
            val intent = Intent(context, CallMeForegroundService::class.java).apply {
                action = ACTION_START
            }
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, CallMeForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
