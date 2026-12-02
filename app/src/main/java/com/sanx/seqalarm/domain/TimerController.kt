package com.sanx.seqalarm.domain

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.PowerManager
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
import com.sanx.seqalarm.widget.SeqAlarmGlanceWidget
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class TimerController(
    private val context: Context,
    private val repository: AppRepository,
    private val scheduler: AlarmScheduler
) {

    private val stateMutex = Mutex()

    private val notificationManager: NotificationManager
        get() = context.getSystemService(NotificationManager::class.java)

    suspend fun startPlan(planId: String) = stateMutex.withLock {
        val plans = repository.getPlansSnapshot()
        val plan = plans.find { it.id == planId } ?: plans.firstOrNull() ?: return@withLock
        if (plan.steps.isEmpty()) return@withLock

        stopRingingServiceIfNeeded()
        cancelStatusAndAntiForgetNotifications()
        scheduler.cancelAntiForget()

        val now = System.currentTimeMillis()
        val nextState = RunStateMachine.startPlan(plan, now)
        repository.selectPlan(plan.id)
        repository.updateRunState { nextState }
        scheduleAlarmForState(plan, nextState)
        SeqAlarmGlanceWidget.requestUpdate(context)
    }

    suspend fun pauseCurrentStep() = stateMutex.withLock {
        val state = repository.getRunStateSnapshot()
        if (state.status != RunStatus.RUNNING) return@withLock
        scheduler.cancelMainAlarm()
        val nextState = RunStateMachine.pauseCurrentStep(state, System.currentTimeMillis())
        repository.updateRunState { nextState }
        SeqAlarmGlanceWidget.requestUpdate(context)
    }

    suspend fun resumeCurrentStep() = stateMutex.withLock {
        val state = repository.getRunStateSnapshot()
        if (state.status != RunStatus.PAUSED_MANUAL) return@withLock
        val plan = findPlan(state.planId) ?: return@withLock
        val nextState = RunStateMachine.resumeCurrentStep(state, System.currentTimeMillis())
        repository.updateRunState { nextState }
        scheduleAlarmForState(plan, nextState)
        SeqAlarmGlanceWidget.requestUpdate(context)
    }

    suspend fun extendCurrentStep(deltaMs: Long) = stateMutex.withLock {
        val state = repository.getRunStateSnapshot()
        if (state.status != RunStatus.RUNNING && state.status != RunStatus.PAUSED_MANUAL) return@withLock
        val plan = findPlan(state.planId) ?: return@withLock
        val nextState = RunStateMachine.extendCurrentStep(state, deltaMs, System.currentTimeMillis())
        repository.updateRunState { nextState }
        if (nextState.status == RunStatus.RUNNING) {
            scheduleAlarmForState(plan, nextState)
        }
        SeqAlarmGlanceWidget.requestUpdate(context)
    }

    suspend fun snoozeRinging(deltaMs: Long) = stateMutex.withLock {
        val state = repository.getRunStateSnapshot()
        if (state.status != RunStatus.RINGING) return@withLock
        val plan = findPlan(state.planId) ?: return@withLock

        stopRingingServiceIfNeeded()
        notificationManager.cancel(NotificationChannels.NOTIF_ID_ALARM)

        val nextState = RunStateMachine.snoozeRinging(state, deltaMs, System.currentTimeMillis())
        repository.updateRunState { nextState }
        scheduleAlarmForState(plan, nextState)
        SeqAlarmGlanceWidget.requestUpdate(context)
    }

    suspend fun skipCurrentStep() {
        val canSkip = stateMutex.withLock {
            val state = repository.getRunStateSnapshot()
            if (state.status != RunStatus.RUNNING && state.status != RunStatus.PAUSED_MANUAL) {
                false
            } else {
                scheduler.cancelMainAlarm()
                true
            }
        }
        if (canSkip) {
            acknowledgeAlarm()
        }
    }

    suspend fun onAlarmTriggered(isTest: Boolean) {
        if (isTest) return
        stateMutex.withLock {
            val now = System.currentTimeMillis()
            repository.updateRunState { state ->
                RunStateMachine.onAlarmTriggered(state, now)
            }
            SeqAlarmGlanceWidget.requestUpdate(context)
        }
    }

    suspend fun acknowledgeAlarm() = stateMutex.withLock {
        stopRingingServiceIfNeeded()
        notificationManager.cancel(NotificationChannels.NOTIF_ID_ALARM)

        val state = repository.getRunStateSnapshot()
        if (state.status == RunStatus.IDLE || state.status == RunStatus.COMPLETED) return@withLock
        val plan = findPlan(state.planId) ?: run {
            cancelRunLocked()
            return@withLock
        }

        val now = System.currentTimeMillis()
        var nextState = RunStateMachine.acknowledgeAlarm(state, plan, now)

        if (nextState.status == RunStatus.WAITING_CONTINUE) {
            val settings = repository.getSettingsSnapshot()
            val antiForgetAt = RunStateMachine.computeNextAntiForgetTrigger(plan, settings, now)
            if (antiForgetAt != null) {
                nextState = nextState.copy(nextAntiForgetAtMs = antiForgetAt)
                scheduler.scheduleAntiForget(antiForgetAt)
            }
            repository.updateRunState { nextState }
            postWaitingStatusNotification(plan, nextState)
        } else {
            repository.updateRunState { nextState }
            scheduler.cancelAntiForget()
            cancelStatusAndAntiForgetNotifications()
        }
        SeqAlarmGlanceWidget.requestUpdate(context)
    }

    suspend fun continueNextStep() = stateMutex.withLock {
        val state = repository.getRunStateSnapshot()
        if (state.status != RunStatus.WAITING_CONTINUE) return@withLock
        val plan = findPlan(state.planId) ?: return@withLock

        stopRingingServiceIfNeeded()
        scheduler.cancelAntiForget()
        cancelStatusAndAntiForgetNotifications()

        val nextState = RunStateMachine.continueNextStep(state, plan, System.currentTimeMillis())
        repository.updateRunState { nextState }

        if (nextState.status == RunStatus.RUNNING) {
            scheduleAlarmForState(plan, nextState)
        }
        SeqAlarmGlanceWidget.requestUpdate(context)
    }

    suspend fun onAntiForgetTriggered() = stateMutex.withLock {
        val state = repository.getRunStateSnapshot()
        val settings = repository.getSettingsSnapshot()
        if (state.status != RunStatus.WAITING_CONTINUE || !settings.antiForgetEnabled) {
            return@withLock
        }

        val plan = findPlan(state.planId) ?: return@withLock
        val nextStep = plan.steps.getOrNull(state.currentStepIndex + 1) ?: return@withLock

        val maxCount = settings.maxAntiForgetCount.coerceAtLeast(1)
        if (state.antiForgetCount >= maxCount) {
            postAntiForgetLimitNotification(plan, state, nextStep.durationMinutes, nextStep.label)
            repository.updateRunState { it.copy(nextAntiForgetAtMs = 0L) }
            scheduler.cancelAntiForget()
            SeqAlarmGlanceWidget.requestUpdate(context)
            return@withLock
        }

        val now = System.currentTimeMillis()
        val newCount = state.antiForgetCount + 1
        val nextAt = RunStateMachine.computeNextAntiForgetTrigger(plan, settings, now)
        repository.updateRunState {
            it.copy(
                antiForgetCount = newCount,
                nextAntiForgetAtMs = nextAt ?: 0L
            )
        }

        val nextDuration = DurationFormatter.formatMinutes(nextStep.durationMinutes)
        val nextLabel = nextStep.label.ifBlank { "第 ${state.currentStepIndex + 2} 段" }
        val elapsedMinutes = ((now - state.waitingSinceMs).coerceAtLeast(0L) / 60_000L).toInt()

        postAntiForgetNotification(
            title = "别忘了继续计时（已暂停 $elapsedMinutes 分钟 · 第 $newCount/$maxCount 次）",
            text = "「${plan.name}」下一段：$nextDuration · $nextLabel"
        )

        if (nextAt != null) {
            scheduler.scheduleAntiForget(nextAt)
        }
        SeqAlarmGlanceWidget.requestUpdate(context)
    }

    suspend fun syncAntiForgetWithSettings() = stateMutex.withLock {
        val state = repository.getRunStateSnapshot()
        if (state.status != RunStatus.WAITING_CONTINUE) return@withLock

        val settings = repository.getSettingsSnapshot()
        if (!settings.antiForgetEnabled) {
            scheduler.cancelAntiForget()
            notificationManager.cancel(NotificationChannels.NOTIF_ID_ANTI_FORGET)
            repository.updateRunState { it.copy(nextAntiForgetAtMs = 0L) }
            SeqAlarmGlanceWidget.requestUpdate(context)
            return@withLock
        }

        val plan = findPlan(state.planId) ?: return@withLock
        val maxCount = settings.maxAntiForgetCount.coerceAtLeast(1)
        if (state.antiForgetCount >= maxCount) {
            scheduler.cancelAntiForget()
            repository.updateRunState { it.copy(nextAntiForgetAtMs = 0L) }
        } else {
            val nextAt = RunStateMachine.computeNextAntiForgetTrigger(plan, settings, System.currentTimeMillis())
            if (nextAt != null) {
                repository.updateRunState { it.copy(nextAntiForgetAtMs = nextAt) }
                scheduler.scheduleAntiForget(nextAt)
            }
        }
        SeqAlarmGlanceWidget.requestUpdate(context)
    }

    suspend fun silenceAntiForgetRinging() = stateMutex.withLock {
        stopRingingServiceIfNeeded()
        notificationManager.cancel(NotificationChannels.NOTIF_ID_ANTI_FORGET)
    }

    suspend fun cancelRun() = stateMutex.withLock {
        cancelRunLocked()
    }

    suspend fun restoreAfterBoot() {
        restoreAfterSystemEvent()
    }

    suspend fun restoreAfterSystemEvent() = stateMutex.withLock {
        val state = repository.getRunStateSnapshot()
        val plan = findPlan(state.planId)
        val now = System.currentTimeMillis()

        if (plan != null) {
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
                    if (settings.antiForgetEnabled && state.antiForgetCount < settings.maxAntiForgetCount.coerceAtLeast(1)) {
                        val targetAt = when {
                            state.nextAntiForgetAtMs > now -> state.nextAntiForgetAtMs
                            state.nextAntiForgetAtMs in 1L..now -> now + 10_000L
                            else -> RunStateMachine.computeNextAntiForgetTrigger(plan, settings, now)
                        }
                        if (targetAt != null) {
                            repository.updateRunState { it.copy(nextAntiForgetAtMs = targetAt) }
                            scheduler.scheduleAntiForget(targetAt)
                        }
                    }
                }
                else -> Unit
            }
        }
        SeqAlarmGlanceWidget.requestUpdate(context)
    }

    private suspend fun cancelRunLocked() {
        stopRingingServiceIfNeeded()
        scheduler.cancelMainAlarm()
        scheduler.cancelAntiForget()
        notificationManager.cancel(NotificationChannels.NOTIF_ID_ALARM)
        cancelStatusAndAntiForgetNotifications()

        val selectedId = repository.getSelectedPlanIdSnapshot()
        repository.updateRunState { RunStateMachine.cancelRun(selectedId) }
        SeqAlarmGlanceWidget.requestUpdate(context)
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
            nextStepPreview = nextPreview,
            actionNote = step.actionNote,
            nextActionNote = nextStep?.actionNote.orEmpty(),
            dismissMode = plan.dismissMode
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

    private fun postAntiForgetLimitNotification(
        plan: ReminderPlan,
        state: ActiveRunState,
        nextDurationMinutes: Int,
        nextStepLabel: String
    ) {
        val nextDuration = DurationFormatter.formatMinutes(nextDurationMinutes)
        val nextLabel = nextStepLabel.ifBlank { "第 ${state.currentStepIndex + 2} 段" }
        postAntiForgetNotification(
            title = "已达防遗忘提醒上限，流程仍在等待继续",
            text = "「${plan.name}」下一段：$nextDuration · $nextLabel"
        )
    }

    private fun postAntiForgetNotification(title: String, text: String) {
        val serviceIntent = Intent(context, AlarmRingingService::class.java).apply {
            putExtra(AlarmScheduler.EXTRA_IS_ANTI_FORGET, true)
            putExtra(AlarmScheduler.EXTRA_ANTI_FORGET_TITLE, title)
            putExtra(AlarmScheduler.EXTRA_ANTI_FORGET_TEXT, text)
        }
        val startedService = runCatching {
            context.startForegroundService(serviceIntent)
            true
        }.getOrDefault(false)
        if (startedService) return

        val openIntent = TimerActionReceiver.mainActivityPendingIntent(context, silenceAntiForget = true)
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
            .setContentTitle(title)
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(false)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .addAction(0, "继续下一段", continueIntent)
            .addAction(0, "取消本轮", cancelIntent)
            .build()

        runCatching {
            // Cancel prior notification so OEM ROMs treat this as a fresh high-priority alert
            notificationManager.cancel(NotificationChannels.NOTIF_ID_ANTI_FORGET)
            notificationManager.notify(NotificationChannels.NOTIF_ID_ANTI_FORGET, notification)
        }
        wakeScreenBriefly()
    }

    @Suppress("DEPRECATION")
    private fun wakeScreenBriefly() {
        runCatching {
            val pm = context.getSystemService(PowerManager::class.java) ?: return
            if (!pm.isInteractive) {
                val screenLock = pm.newWakeLock(
                    PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                    "seqalarm:antiforget_screen"
                )
                screenLock.setReferenceCounted(false)
                screenLock.acquire(5_000L)
            }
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
