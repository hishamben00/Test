package com.example.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.model.EmergencyAlert
import com.example.model.UnitGroup

object NotificationHelper {
    const val CHANNEL_EMERGENCY = "smart_pager_emergency"
    const val CHANNEL_AMBULANCE = "smart_pager_ambulance"
    const val CHANNEL_TEST = "smart_pager_test"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val alarmAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val fireChannel = NotificationChannel(
            CHANNEL_EMERGENCY,
            "Emergency Fire & Command Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "High-priority Civil Protection fire response and command alerts"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 350, 150, 350, 150, 450)
            setSound(android.provider.Settings.System.DEFAULT_ALARM_ALERT_URI, alarmAttrs)
        }

        val ambChannel = NotificationChannel(
            CHANNEL_AMBULANCE,
            "Ambulance & Medical Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Ambulance response emergency dispatches"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 250, 120, 250)
            setSound(android.provider.Settings.System.DEFAULT_NOTIFICATION_URI, alarmAttrs)
        }

        val testChannel = NotificationChannel(
            CHANNEL_TEST,
            "Test Mode Drills",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Non-operational test notifications"
        }

        manager.createNotificationChannels(listOf(fireChannel, ambChannel, testChannel))
    }

    fun getNotificationPermissionStatus(context: Context): String {
        val enabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        if (!enabled) return "DENIED"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            return if (granted) "GRANTED" else "DENIED"
        }
        return "GRANTED"
    }

    fun postEmergencyNotification(
        context: Context,
        alert: EmergencyAlert,
        unitGroup: UnitGroup
    ): Boolean {
        if (getNotificationPermissionStatus(context) != "GRANTED") {
            return false
        }
        ensureChannels(context)
        val channelId = when {
            alert.testMode -> CHANNEL_TEST
            unitGroup == UnitGroup.AMBULANCE_RESPONSE -> CHANNEL_AMBULANCE
            else -> CHANNEL_EMERGENCY
        }

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("alertId", alert.id)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            alert.id.hashCode(),
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (alert.testMode) {
            "TEST — NOT A REAL EMERGENCY [${alert.primaryUnitName}]"
        } else {
            "${alert.messageType} • ${alert.primaryUnitName}"
        }

        val body = buildString {
            append(alert.locationAddress)
            if (alert.additionalInstructions.isNotBlank()) {
                append(" — ")
                append(alert.additionalInstructions)
            }
        }

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(if (alert.testMode) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_MAX)
            .setCategory(if (alert.testMode) NotificationCompat.CATEGORY_STATUS else NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(alert.id.hashCode(), notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }
}
