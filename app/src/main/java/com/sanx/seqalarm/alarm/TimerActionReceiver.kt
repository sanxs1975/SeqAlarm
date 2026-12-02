package com.sanx.seqalarm.alarm

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.sanx.seqalarm.SeqAlarmApp
import com.sanx.seqalarm.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class TimerActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val app = context.applicationContext as SeqAlarmApp

        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    ACTION_ACKNOWLEDGE -> app.timerController.acknowledgeAlarm()
                    ACTION_STOP_TEST -> {
                        val stopIntent = Intent(context, AlarmRingingService::class.java).apply {
                            action = AlarmRingingService.ACTION_STOP
                        }
                        runCatching { context.startService(stopIntent) }
                        context.getSystemService(NotificationManager::class.java)
                            ?.cancel(NotificationChannels.NOTIF_ID_ALARM)
                    }
                    ACTION_CONTINUE_NEXT -> app.timerController.continueNextStep()
                    ACTION_CANCEL_RUN -> app.timerController.cancelRun()
                    ACTION_SNOOZE_5M -> app.timerController.snoozeRinging(5 * 60_000L)
                    ACTION_SILENCE_ANTI_FORGET -> app.timerController.silenceAntiForgetRinging()
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_ACKNOWLEDGE = "com.sanx.seqalarm.ACTION_ACKNOWLEDGE"
        const val ACTION_STOP_TEST = "com.sanx.seqalarm.ACTION_STOP_TEST"
        const val ACTION_CONTINUE_NEXT = "com.sanx.seqalarm.ACTION_CONTINUE_NEXT"
        const val ACTION_CANCEL_RUN = "com.sanx.seqalarm.ACTION_CANCEL_RUN"
        const val ACTION_SNOOZE_5M = "com.sanx.seqalarm.ACTION_SNOOZE_5M"
        const val ACTION_SILENCE_ANTI_FORGET = "com.sanx.seqalarm.ACTION_SILENCE_ANTI_FORGET"

        fun actionPendingIntent(context: Context, action: String, reqCode: Int): PendingIntent {
            val intent = Intent(context, TimerActionReceiver::class.java).apply {
                this.action = action
            }
            return PendingIntent.getBroadcast(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun mainActivityPendingIntent(
            context: Context,
            silenceAntiForget: Boolean = false
        ): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                if (silenceAntiForget) {
                    putExtra(AlarmScheduler.EXTRA_SILENCE_ANTI_FORGET, true)
                }
            }
            return PendingIntent.getActivity(
                context,
                if (silenceAntiForget) 304 else 300,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
