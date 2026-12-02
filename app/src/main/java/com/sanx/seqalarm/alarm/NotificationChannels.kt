package com.sanx.seqalarm.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.RingtoneManager

object NotificationChannels {
    const val CHANNEL_ALARM = "alarm_ringing_v1"
    const val CHANNEL_ANTI_FORGET = "anti_forget_v2"
    private const val LEGACY_CHANNEL_ANTI_FORGET = "anti_forget_v1"
    const val CHANNEL_STATUS = "timer_status_v1"

    const val NOTIF_ID_ALARM = 1001
    const val NOTIF_ID_ANTI_FORGET = 1002
    const val NOTIF_ID_STATUS = 1003

    fun ensureCreated(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        runCatching { manager.deleteNotificationChannel(LEGACY_CHANNEL_ANTI_FORGET) }

        val alarmChannel = NotificationChannel(
            CHANNEL_ALARM,
            "正点强提醒",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "倒计时结束时的全屏闹钟强提醒"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setBypassDnd(true)
            enableLights(true)
            // Audio and vibration are controlled directly by AlarmRingingService on USAGE_ALARM
            setSound(null, null)
            enableVibration(false)
        }

        val antiForgetSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val antiForgetChannel = NotificationChannel(
            CHANNEL_ANTI_FORGET,
            "等待继续 · 防遗忘提醒",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "点击「知道了」暂停后，若长时间未点「继续」则定期提醒"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setBypassDnd(true)
            enableLights(true)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 400, 180, 400, 180, 400)
            setSound(
                antiForgetSound,
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
        }

        val statusChannel = NotificationChannel(
            CHANNEL_STATUS,
            "计时状态栏",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "暂停等待继续时的常驻快捷操作栏"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setSound(null, null)
            enableVibration(false)
        }

        manager.createNotificationChannels(listOf(alarmChannel, antiForgetChannel, statusChannel))
    }
}
