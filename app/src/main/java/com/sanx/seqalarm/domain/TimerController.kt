package com.sanx.seqalarm.domain

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.sanx.seqalarm.R
import com.sanx.seqalarm.alarm.AlarmRingingService
import com.sanx.seqalarm.alarm.AlarmScheduler
import com.sanx.seqalarm.alarm.NotificationChannels
import com.sanx.seqalarm.alarm.TimerActionReceiver
import com.sanx.seqalarm.data.AppRepository
import com.sanx.seqalarm.model.ActiveRunState
import com.sanx.seqalarm.model.ReminderPlan
import com.sanx.seqalarm.model.RunStatus
import com.sanx.seqalarm.ui.MainActivity

class TimerController(
    private val context: Context,
    private val repository: AppRepository,
    private val scheduler: AlarmScheduler
) {

    private val notificationManager: NotificationManager
        get() = context.getSystemService(NotificationManager::class.java)

    suspend fun startPlan(planId: String) {
        val plans = repository.getPlansSnapshot()
        val plan = plans.find { it.id == planId } ?: plans.firstOrNull() ?: return
        if (plan.steps.isEmpty()) return

        stopRingingServiceIfNeeded()
        cancelStatusAndAntiForgetNotifications()
        scheduler.cancelAntiForget()

        val now = System.currentTimeMillis()
        val nextState = RunStateMachine.startPlan(plan, now)
        repository.selectPlan(plan.id)
        repository.updateRunState { nextState }
        scheduleAlarmForState(plan, nextState)
    }

    suspend fun pauseCurrentStep() {
        val state = repository.getRunStateSnapshot()
        if (state.status != RunStatus.RUNNING) return
        scheduler.cancelMainAlarm()
        val nextState = RunStateMachine.pauseCurrentStep(state, System.currentTimeMillis())
        repository.updateRunState { nextState }
    }

    suspend fun resumeCurrentStep() {
        val state = repository.getRunStateSnapshot()
        if (state.status != RunStatus.PAUSED_MANUAL) return
        val plan = findPlan(state.planId) ?: return
        val nextState = RunStateMachine.resumeCurrentStep(state, System.currentTimeMillis())
        repository.updateRunState { nextState }
        scheduleAlarmForState(plan, nextState)
    }

    suspend fun skipCurrentStep() {
        val state = repository.getRunStateSnapshot()
        if (state.status != RunStatus.RUNNING && state.status != RunStatus.PAUSED_MANUAL) return
        scheduler.cancelMainAlarm()
        acknowledgeAlarm()
    }

    suspend fun onAlarmTriggered(isTest: Boolean) {
        if (isTest) return
        repository.updateRunState { state ->
            RunStateMachine.onAlarmTriggered(state)
        }
    }

    suspend fun acknowledgeAlarm() {
        stopRingingServiceIfNeeded()
        notificationManager.cancel(NotificationChannels.NOTIF_ID_ALARM)

        val state = repository.getRunStateSnapshot()
        if (state.status == RunStatus.IDLE || state.status == RunStatus.COMPLETED) return
        val plan = findPlan(state.planId) ?: run {
            cancelRun()
            return
        }

        val now = System.currentTimeMillis()
        val nextState = RunStateMachine.acknowledgeAlarm(state, plan, now)
        repository.updateRunState { nextState }

        if (nextState.status == RunStatus.WAITING_CONTINUE) {
            val settings = repository.getSettingsSnapshot()
            val antiForgetAt = RunStateMachine.computeNextAntiForgetTrigger(settings, now)
            if (antiForgetAt != null) {
                scheduler.scheduleAntiForget(antiForgetAt)
            }
            postWaitingStatusNotification(plan, nextState)
        } else {
            scheduler.cancelAntiForget()
            cancelStatusAndAntiForgetNotifications()
        }
    }

    suspend fun continueNextStep() {
        val state = repository.getRunStateSnapshot()
        if (state.status != RunStatus.WAITING_CONTINUE) return
        val plan = findPlan(state.planId) ?: return

        scheduler.cancelAntiForget()
        cancelStatusAndAntiForgetNotifications()

        val nextState = RunStateMachine.continueNextStep(state, plan, System.currentTimeMillis())
        repository.updateRunState { nextState }

        if (nextState.status == RunStatus.RUNNING) {
            scheduleAlarmForState(plan, nextState)
        }
    }

    suspend fun cancelRun() {
        stopRingingServiceIfNeeded()
        scheduler.cancelMainAlarm()
        scheduler.cancelAntiForget()
        notificationManager.cancel(NotificationChannels.NOTIF_ID_ALARM)
        cancelStatusAndAntiForgetNotifications()

        val selectedId = repository.getSelectedPlanIdSnapshot()
        repository.updateRunState { RunStateMachine.cancelRun(selectedId) }
    }

    suspend fun restoreAfterBoot() {
        val state = repository.getRunStateSnapshot()
        val plan = findPlan(state.planId) ?: return
        val now = System.currentTimeMillis()

        when (state.status) {
            RunStatus.RUNNING -> {
                if (state.stepEndTimeMs > now) {
                    scheduleAlarmForState(plan, state)
                } else {
                    scheduler.triggerImmediateAlarm(plan, state)
                }
            }
            RunStatus.WAITING_CONTINUE -> {
                postWaitingStatusNotification(plan, state)
                val settings = repository.getSettingsSnapshot()
                val antiForgetAt = RunStateMachine.computeNextAntiForgetTrigger(settings, now)
                if (antiForgetAt != null) {
                    scheduler.scheduleAntiForget(antiForgetAt)
                }
            }
            else -> Unit
        }
    }

    private suspend fun findPlan(planId: String): ReminderPlan? {
        val plans = repository.getPlansSnapshot()
        return plans.find { it.id == planId } ?: plans.firstOrNull()
    }

    private fun scheduleAlarmForState(plan: ReminderPlan, state: ActiveRunState) {
        val step = plan.steps.getOrNull(state.currentStepIndex) ?: return
        val nextStep = plan.steps.getOrNull(state.currentStepIndex + 1)
        val stepLabel = step.label.ifBlank { "第 ${state.currentStepIndex + 1} 段" }
        val nextPreview = if (nextStep != null) {
            val nextLabel = nextStep.label.ifBlank { "第 ${state.currentStepIndex + 2} 段" }
            "${DurationFormatter.formatMinutes(nextStep.durationMinutes)} · $nextLabel"
        } else {
            ""
        }
        scheduler.scheduleMainAlarm(
            triggerAtMs = state.stepEndTimeMs,
            planName = plan.name,
            stepIndex = state.currentStepIndex,
            totalSteps = plan.steps.size,
            stepDurationMinutes = step.durationMinutes,
            stepLabel = stepLabel,
            nextStepPreview = nextPreview
        )
    }

    private fun postWaitingStatusNotification(plan: ReminderPlan, state: ActiveRunState) {
        val nextStep = plan.steps.getOrNull(state.currentStepIndex + 1) ?: return
        val nextDuration = DurationFormatter.formatMinutes(nextStep.durationMinutes)
        val nextLabel = nextStep.label.ifBlank { "第 ${state.currentStepIndex + 2} 段" }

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

        val notification = NotificationCompat.Builder(context, NotificationChannels.CHANNEL_STATUS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("${plan.name} · 已暂停等待继续")
            .setContentText("下一段：$nextDuration（$nextLabel）")
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openIntent)
            .addAction(0, "继续下一段", continueIntent)
            .addAction(0, "取消本轮", cancelIntent)
            .build()

        runCatching {
            notificationManager.notify(NotificationChannels.NOTIF_ID_STATUS, notification)
        }
    }

    private fun stopRingingServiceIfNeeded() {
        val stopIntent = Intent(context, AlarmRingingService::class.java).apply {
            action = AlarmRingingService.ACTION_STOP
        }
        runCatching { context.startService(stopIntent) }
    }

    private fun cancelStatusAndAntiForgetNotifications() {
        notificationManager.cancel(NotificationChannels.NOTIF_ID_STATUS)
        notificationManager.cancel(NotificationChannels.NOTIF_ID_ANTI_FORGET)
    }
}
