package com.sanx.seqalarm.domain

import com.sanx.seqalarm.model.ActiveRunState
import com.sanx.seqalarm.model.AppSettings
import com.sanx.seqalarm.model.ReminderPlan
import com.sanx.seqalarm.model.RunStatus

/**
 * Pure state-transition functions for sequential interval timing.
 * Guarantees that acknowledging an alarm NEVER auto-starts the next interval.
 */
object RunStateMachine {

    fun startPlan(plan: ReminderPlan, nowMs: Long): ActiveRunState {
        if (plan.steps.isEmpty()) return ActiveRunState(planId = plan.id, status = RunStatus.IDLE)
        val firstDurationMs = plan.steps.first().durationMinutes.coerceAtLeast(1) * 60_000L
        return ActiveRunState(
            planId = plan.id,
            status = RunStatus.RUNNING,
            currentStepIndex = 0,
            stepEndTimeMs = nowMs + firstDurationMs,
            remainingMsWhenPaused = 0L,
            completedStepTimesMs = emptyMap(),
            waitingSinceMs = 0L,
            antiForgetCount = 0
        )
    }

    fun pauseCurrentStep(state: ActiveRunState, nowMs: Long): ActiveRunState {
        if (state.status != RunStatus.RUNNING) return state
        val remaining = (state.stepEndTimeMs - nowMs).coerceAtLeast(1_000L)
        return state.copy(
            status = RunStatus.PAUSED_MANUAL,
            remainingMsWhenPaused = remaining,
            stepEndTimeMs = 0L
        )
    }

    fun resumeCurrentStep(state: ActiveRunState, nowMs: Long): ActiveRunState {
        if (state.status != RunStatus.PAUSED_MANUAL) return state
        val remaining = state.remainingMsWhenPaused.coerceAtLeast(1_000L)
        return state.copy(
            status = RunStatus.RUNNING,
            stepEndTimeMs = nowMs + remaining,
            remainingMsWhenPaused = 0L
        )
    }

    fun onAlarmTriggered(state: ActiveRunState): ActiveRunState {
        if (state.status != RunStatus.RUNNING && state.status != RunStatus.PAUSED_MANUAL) {
            return state
        }
        return state.copy(status = RunStatus.RINGING)
    }

    fun acknowledgeAlarm(
        state: ActiveRunState,
        plan: ReminderPlan,
        nowMs: Long
    ): ActiveRunState {
        val stepIndex = state.currentStepIndex.coerceIn(0, (plan.steps.size - 1).coerceAtLeast(0))
        val updatedCompleted = state.completedStepTimesMs.toMutableMap().apply {
            put(stepIndex, nowMs)
        }
        val isLastStep = stepIndex >= plan.steps.lastIndex
        return if (isLastStep) {
            state.copy(
                status = RunStatus.COMPLETED,
                stepEndTimeMs = 0L,
                remainingMsWhenPaused = 0L,
                completedStepTimesMs = updatedCompleted,
                waitingSinceMs = 0L,
                antiForgetCount = 0
            )
        } else {
            state.copy(
                status = RunStatus.WAITING_CONTINUE,
                stepEndTimeMs = 0L,
                remainingMsWhenPaused = 0L,
                completedStepTimesMs = updatedCompleted,
                waitingSinceMs = nowMs,
                antiForgetCount = 0
            )
        }
    }

    fun continueNextStep(
        state: ActiveRunState,
        plan: ReminderPlan,
        nowMs: Long
    ): ActiveRunState {
        if (state.status != RunStatus.WAITING_CONTINUE) return state
        val nextIndex = state.currentStepIndex + 1
        if (nextIndex >= plan.steps.size) {
            return state.copy(
                status = RunStatus.COMPLETED,
                stepEndTimeMs = 0L,
                waitingSinceMs = 0L,
                antiForgetCount = 0
            )
        }
        val nextDurationMs = plan.steps[nextIndex].durationMinutes.coerceAtLeast(1) * 60_000L
        return state.copy(
            status = RunStatus.RUNNING,
            currentStepIndex = nextIndex,
            stepEndTimeMs = nowMs + nextDurationMs,
            remainingMsWhenPaused = 0L,
            waitingSinceMs = 0L,
            antiForgetCount = 0
        )
    }

    fun cancelRun(planId: String): ActiveRunState {
        return ActiveRunState(
            planId = planId,
            status = RunStatus.IDLE
        )
    }

    fun computeNextAntiForgetTrigger(settings: AppSettings, nowMs: Long): Long? {
        if (!settings.antiForgetEnabled) return null
        val intervalMs = settings.antiForgetIntervalMinutes.coerceAtLeast(1) * 60_000L
        return nowMs + intervalMs
    }
}
