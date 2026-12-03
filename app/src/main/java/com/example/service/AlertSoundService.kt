package com.example.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.model.SoundToneType

class AlertSoundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_SOUND -> {
                AlertSoundPlayer.stopSound()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_PLAY_ALERT -> {
                val alertId = intent.getStringExtra(EXTRA_ALERT_ID).orEmpty()
                val title = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "Smart Pager Alert" }
                val toneName = intent.getStringExtra(EXTRA_TONE_TYPE)
                val toneType = SoundToneType.fromRaw(toneName)
                val repeatCount = intent.getIntExtra(EXTRA_REPEAT_COUNT, 3)

                NotificationHelper.ensureChannels(this)
                val notification = buildForegroundNotification(title)
                startForeground(FOREGROUND_NOTIFICATION_ID, notification)

                AlertSoundPlayer.playAlertSound(
                    context = this,
                    alertId = alertId,
                    toneType = toneType,
                    repeatCount = repeatCount
                )
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        AlertSoundPlayer.stopSound()
        super.onDestroy()
    }

    private fun buildForegroundNotification(title: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this, 0, openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, AlertSoundService::class.java).apply {
            action = ACTION_STOP_SOUND
        }
        val stopPending = PendingIntent.getService(
            this, 1, stopIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, NotificationHelper.CHANNEL_EMERGENCY)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText("Emergency audio active — tap Stop Sound to silence")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setContentIntent(openPending)
            .addAction(android.R.drawable.ic_lock_silent_mode, "Stop Sound", stopPending)
            .build()
    }

    companion object {
        const val ACTION_PLAY_ALERT = "com.example.action.PLAY_ALERT"
        const val ACTION_STOP_SOUND = "com.example.action.STOP_SOUND"
        const val EXTRA_ALERT_ID = "extra_alert_id"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_TONE_TYPE = "extra_tone_type"
        const val EXTRA_REPEAT_COUNT = "extra_repeat_count"
        private const val FOREGROUND_NOTIFICATION_ID = 4401

        fun startAlertAlarm(
            context: Context,
            alertId: String,
            title: String,
            toneType: SoundToneType,
            repeatCount: Int = 3
        ) {
            val intent = Intent(context, AlertSoundService::class.java).apply {
                action = ACTION_PLAY_ALERT
                putExtra(EXTRA_ALERT_ID, alertId)
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_TONE_TYPE, toneType.name)
                putExtra(EXTRA_REPEAT_COUNT, repeatCount)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopAlertAlarm(context: Context) {
            AlertSoundPlayer.stopSound()
            val intent = Intent(context, AlertSoundService::class.java).apply {
                action = ACTION_STOP_SOUND
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
            }
        }
    }
}
