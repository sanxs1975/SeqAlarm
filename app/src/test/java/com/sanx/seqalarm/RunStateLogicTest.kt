package com.sanx.seqalarm.domain

import com.sanx.seqalarm.data.BuiltInTemplates
import com.sanx.seqalarm.model.AppSettings
import com.sanx.seqalarm.model.DismissMode
import com.sanx.seqalarm.model.IntervalStep
import com.sanx.seqalarm.model.ReminderPlan
import com.sanx.seqalarm.model.RunStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RunStateLogicTest {

    private val samplePlan = ReminderPlan(
        id = "p1",
        name = "测试序列",
        steps = listOf(
            IntervalStep(id = "s1", durationMinutes = 30, label = "准备"),
            IntervalStep(id = "s2", durationMinutes = 60, label = "推进"),
            IntervalStep(id = "s3", durationMinutes = 90, label = "收尾")
        )
    )

    @Test
    fun acknowledgeAlarm_pausesAndNeverAutoStartsNextStep() {
        val t0 = 1_000_000L
        var state = RunStateMachine.startPlan(samplePlan, t0)
        assertEquals(RunStatus.RUNNING, state.status)
        assertEquals(0, state.currentStepIndex)
        assertEquals(t0 + 30 * 60_000L, state.stepEndTimeMs)

        state = RunStateMachine.onAlarmTriggered(state)
        assertEquals(RunStatus.RINGING, state.status)

        val tAck = t0 + 30 * 60_000L
        state = RunStateMachine.acknowledgeAlarm(state, samplePlan, tAck)
        assertEquals(RunStatus.WAITING_CONTINUE, state.status)
        assertEquals(0, state.currentStepIndex)
        assertEquals(0L, state.stepEndTimeMs)
        assertEquals(tAck, state.waitingSinceMs)
        assertEquals(tAck, state.completedStepTimesMs[0])
    }

    @Test
    fun continueNextStep_startsNextIntervalAndCompletesAtLastStep() {
        val t0 = 1_000_000L
        var state = RunStateMachine.startPlan(samplePlan, t0)
        state = RunStateMachine.onAlarmTriggered(state)
        state = RunStateMachine.acknowledgeAlarm(state, samplePlan, t0 + 1800_000L)

        // User explicitly taps Continue
        val tCont1 = t0 + 2000_000L
        state = RunStateMachine.continueNextStep(state, samplePlan, tCont1)
        assertEquals(RunStatus.RUNNING, state.status)
        assertEquals(1, state.currentStepIndex)
        assertEquals(tCont1 + 60 * 60_000L, state.stepEndTimeMs)

        // Step 2 -> ack -> continue -> Step 3
        state = RunStateMachine.onAlarmTriggered(state)
        state = RunStateMachine.acknowledgeAlarm(state, samplePlan, tCont1 + 3600_000L)
        assertEquals(RunStatus.WAITING_CONTINUE, state.status)

        val tCont2 = tCont1 + 4000_000L
        state = RunStateMachine.continueNextStep(state, samplePlan, tCont2)
        assertEquals(RunStatus.RUNNING, state.status)
        assertEquals(2, state.currentStepIndex)

        // Last step ack -> COMPLETED
        state = RunStateMachine.onAlarmTriggered(state)
        state = RunStateMachine.acknowledgeAlarm(state, samplePlan, tCont2 + 5400_000L)
        assertEquals(RunStatus.COMPLETED, state.status)
        assertTrue(state.completedStepTimesMs.containsKey(2))
    }

    @Test
    fun cancelRun_resetsToIdleAndAntiForgetRespectsSetting() {
        val t0 = 5_000_000L
        val enabledSettings = AppSettings(antiForgetEnabled = true, antiForgetIntervalMinutes = 15)
        val disabledSettings = AppSettings(antiForgetEnabled = false, antiForgetIntervalMinutes = 15)

        assertEquals(t0 + 15 * 60_000L, RunStateMachine.computeNextAntiForgetTrigger(enabledSettings, t0))
        assertNull(RunStateMachine.computeNextAntiForgetTrigger(disabledSettings, t0))

        val cancelled = RunStateMachine.cancelRun("p1")
        assertEquals(RunStatus.IDLE, cancelled.status)
        assertEquals(0, cancelled.currentStepIndex)
        assertEquals(0L, cancelled.stepEndTimeMs)
    }

    @Test
    fun extendCurrentStep_extendsRunningAndPausedStates() {
        val t0 = 1_000_000L
        val running = RunStateMachine.startPlan(samplePlan, t0)
        val extendedRunning = RunStateMachine.extendCurrentStep(running, 5 * 60_000L, t0 + 10_000L)
        assertEquals(t0 + 35 * 60_000L, extendedRunning.stepEndTimeMs)

        val paused = RunStateMachine.pauseCurrentStep(running, t0 + 5 * 60_000L)
        val extendedPaused = RunStateMachine.extendCurrentStep(paused, 5 * 60_000L, t0 + 6 * 60_000L)
        assertEquals(RunStatus.PAUSED_MANUAL, extendedPaused.status)
        assertEquals(30 * 60_000L, extendedPaused.remainingMsWhenPaused)
    }

    @Test
    fun snoozeRinging_returnsToRunningWithDelta() {
        val t0 = 1_000_000L
        var state = RunStateMachine.startPlan(samplePlan, t0)
        val tRing = t0 + 30 * 60_000L
        state = RunStateMachine.onAlarmTriggered(state, tRing)
        assertEquals(RunStatus.RINGING, state.status)
        assertEquals(tRing, state.ringStartedMs)

        val tSnooze = tRing + 15_000L
        state = RunStateMachine.snoozeRinging(state, 5 * 60_000L, tSnooze)
        assertEquals(RunStatus.RUNNING, state.status)
        assertEquals(tSnooze + 5 * 60_000L, state.stepEndTimeMs)
        assertEquals(0L, state.ringStartedMs)
    }

    @Test
    fun effectiveAntiForgetInterval_prefersPlanOverrideOverGlobal() {
        val settings = AppSettings(antiForgetEnabled = true, antiForgetIntervalMinutes = 15)
        val overridePlan = samplePlan.copy(antiForgetIntervalMinutesOverride = 3)
        assertEquals(3, RunStateMachine.effectiveAntiForgetIntervalMinutes(overridePlan, settings))
        assertEquals(15, RunStateMachine.effectiveAntiForgetIntervalMinutes(samplePlan, settings))

        val t0 = 2_000_000L
        assertEquals(t0 + 3 * 60_000L, RunStateMachine.computeNextAntiForgetTrigger(overridePlan, settings, t0))
    }

    @Test
    fun builtInTemplates_containFourValidPresets() {
        assertEquals(4, BuiltInTemplates.all.size)
        BuiltInTemplates.all.forEach { tpl ->
            assertTrue(tpl.name.isNotBlank())
            assertTrue(tpl.steps.isNotEmpty())
            assertTrue(tpl.steps.all { it.durationMinutes > 0 && it.actionNote.isNotBlank() })
        }
        assertEquals(DismissMode.SLIDE_TO_DISMISS, BuiltInTemplates.all[0].dismissMode)
        val copy = BuiltInTemplates.createUserCopy(BuiltInTemplates.all[0])
        assertTrue(copy.id != BuiltInTemplates.all[0].id)
    }
}
