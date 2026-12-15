package com.callme.app.alerts

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import com.callme.app.MainActivity
import com.callme.app.R
import com.callme.app.service.CallMeForegroundService

class AlertController(private val context: Context) {

    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
        vm.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }

    private var activeRingtone: Ringtone? = null
    private var wakeLock: PowerManager.WakeLock? = null

    init {
        ensureChannels()
    }

    fun ensureChannels() {
        val keepAliveChannel = NotificationChannel(
            CHANNEL_KEEPALIVE,
            "群组在线保活",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "保持摇人消息与聊天在后台实时接收"
            setShowBadge(false)
        }

        val summonChannel = NotificationChannel(
            CHANNEL_SUMMON,
            "摇人强提醒",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "收到群友摇人呼叫时弹出强提醒"
            enableVibration(false) // Controlled directly via Vibrator for exact 10s stoppable control
            setSound(null, null)
            lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
        }

        notificationManager.createNotificationChannel(keepAliveChannel)
        notificationManager.createNotificationChannel(summonChannel)
    }

    @Synchronized
    fun triggerSummonAlert(initiatorName: String, playSound: Boolean) {
        acquireBriefWakeLock()
        startTenSecondVibration()
        if (playSound) {
            playAlertTone()
        }
        showSummonNotification(initiatorName)
    }

    @Synchronized
    fun stopSummonAlert() {
        try {
            vibrator.cancel()
        } catch (_: Exception) {
        }
        try {
            activeRingtone?.stop()
            activeRingtone = null
        } catch (_: Exception) {
        }
        notificationManager.cancel(NOTIFICATION_SUMMON_ID)
        releaseWakeLock()
    }

    fun showChatNotification(senderName: String, text: String) {
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TARGET_TAB, 0)
        }
        val pendingOpen = PendingIntent.getActivity(
            context,
            201,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_SUMMON)
            .setSmallIcon(R.drawable.ic_stat_callme)
            .setContentTitle(senderName)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingOpen)
            .build()

        notificationManager.notify(NOTIFICATION_CHAT_ID, notification)
    }

    private fun startTenSecondVibration() {
        try {
            vibrator.cancel()
            // Alternating 700ms vibrate / 300ms pause x 10 cycles = 10,000ms total
            val timings = LongArray(20) { index -> if (index % 2 == 0) 700L else 300L }
            val amplitudes = IntArray(20) { index ->
                if (index % 2 == 0) VibrationEffect.DEFAULT_AMPLITUDE else 0
            }
            val effect = VibrationEffect.createWaveform(timings, amplitudes, -1)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val vibrationAttrs = VibrationAttributes.Builder()
                    .setUsage(VibrationAttributes.USAGE_ALARM)
                    .build()
                vibrator.vibrate(effect, vibrationAttrs)
            } else {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                @Suppress("DEPRECATION")
                vibrator.vibrate(effect, attrs)
            }
        } catch (_: Exception) {
        }
    }

    private fun playAlertTone() {
        try {
            activeRingtone?.stop()
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            val ringtone = RingtoneManager.getRingtone(context, uri)
            if (ringtone != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    ringtone.isLooping = false
                }
                ringtone.audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                ringtone.play()
                activeRingtone = ringtone
            }
        } catch (_: Exception) {
        }
    }

    private fun showSummonNotification(initiatorName: String) {
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TARGET_TAB, 1)
        }
        val pendingOpen = PendingIntent.getActivity(
            context,
            101,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val ackIntent = Intent(context, CallMeForegroundService::class.java).apply {
            action = CallMeForegroundService.ACTION_ACK_SUMMON
        }
        val pendingAck = PendingIntent.getService(
            context,
            102,
            ackIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_SUMMON)
            .setSmallIcon(R.drawable.ic_stat_callme)
            .setContentTitle("🔔 $initiatorName 正在摇人！")
            .setContentText("手机正在震动提醒，点击「收到」停止本机震动")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setTimeoutAfter(10_000L)
            .setContentIntent(pendingOpen)
            .addAction(0, "收到", pendingAck)
            .build()

        notificationManager.notify(NOTIFICATION_SUMMON_ID, notification)
    }

    @Suppress("DEPRECATION")
    private fun acquireBriefWakeLock() {
        try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock?.let { if (it.isHeld) it.release() }
            val wl = pm.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                "CallMe:SummonWakeLock"
            )
            wl.acquire(10_500L)
            wakeLock = wl
        } catch (_: Exception) {
        }
    }

    private fun releaseWakeLock() {
        try {
            wakeLock?.let { if (it.isHeld) it.release() }
            wakeLock = null
        } catch (_: Exception) {
        }
    }

    companion object {
        const val CHANNEL_KEEPALIVE = "callme_keepalive"
        const val CHANNEL_SUMMON = "callme_summon"
        const val NOTIFICATION_KEEPALIVE_ID = 1001
        const val NOTIFICATION_SUMMON_ID = 1002
        const val NOTIFICATION_CHAT_ID = 1003
        const val EXTRA_TARGET_TAB = "extra_target_tab"
    }
}
