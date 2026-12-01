package com.sanx.seqalarm.alarm

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.sanx.seqalarm.R
import com.sanx.seqalarm.SeqAlarmApp
import com.sanx.seqalarm.domain.DurationFormatter
import com.sanx.seqalarm.domain.RunStateMachine
import com.sanx.seqalarm.model.RunStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AntiForgetReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val app = context.applicationContext as SeqAlarmApp

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val state = app.repository.getRunStateSnapshot()
                val settings = app.repository.getSettingsSnapshot()
                if (state.status != RunStatus.WAITING_CONTINUE || !settings.antiForgetEnabled) {
                    return@launch
                }

                val plans = app.repository.getPlansSnapshot()
                val plan = plans.find { it.id == state.planId } ?: plans.firstOrNull() ?: return@launch
                val nextStep = plan.steps.getOrNull(state.currentStepIndex + 1) ?: return@launch

                val newCount = state.antiForgetCount + 1
                app.repository.updateRunState { it.copy(antiForgetCount = newCount) }

                val nextDuration = DurationFormatter.formatMinutes(nextStep.durationMinutes)
                val nextLabel = nextStep.label.ifBlank { "第 ${state.currentStepIndex + 2} 段" }
                val elapsedMinutes = ((System.currentTimeMillis() - state.waitingSinceMs).coerceAtLeast(0L) / 60_000L).toInt()

                val openIntent = TimerActionReceiver.mainActivityPendingIntent(context)
                val continueIntent = TimerActionReceiver.actionPendingIntent(
                    context,
                    TimerActionReceiver.ACTION_CONTINUE_NEXT,
                    reqCode = 301
                )
                val cancelIntent = TimerActionReceiver.actionPendingIntent(
                    context,
                    TimerActionReceiver.ACTION_CANCEL_RUN,
                    reqCode = 302
                )

                val notification = NotificationCompat.Builder(context, NotificationChannels.CHANNEL_ANTI_FORGET)
                    .setSmallIcon(R.drawable.ic_launcher_foreground)
                    .setContentTitle("别忘了继续计时（已暂停 $elapsedMinutes 分钟）")
                    .setContentText("「${plan.name}」下一段：$nextDuration · $nextLabel")
                    .setCategory(NotificationCompat.CATEGORY_REMINDER)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                    .setAutoCancel(true)
                    .setContentIntent(openIntent)
                    .addAction(0, "继续下一段", continueIntent)
                    .addAction(0, "取消本轮", cancelIntent)
                    .build()

                val nm = context.getSystemService(NotificationManager::class.java)
                runCatching { nm?.notify(NotificationChannels.NOTIF_ID_ANTI_FORGET, notification) }

                val nextAt = RunStateMachine.computeNextAntiForgetTrigger(settings, System.currentTimeMillis())
                if (nextAt != null) {
                    app.alarmScheduler.scheduleAntiForget(nextAt)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
