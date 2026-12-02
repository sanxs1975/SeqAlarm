package com.sanx.seqalarm.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.sanx.seqalarm.domain.DurationFormatter
import com.sanx.seqalarm.model.ActiveRunState
import com.sanx.seqalarm.model.DismissMode
import com.sanx.seqalarm.model.ReminderPlan
import com.sanx.seqalarm.ui.MainActivity

class AlarmScheduler(private val context: Context) {

    private val alarmManager: AlarmManager
        get() = context.getSystemService(AlarmManager::class.java)

    fun scheduleMainAlarm(
        triggerAtMs: Long,
        planName: String,
        stepIndex: Int,
        totalSteps: Int,
        stepDurationMinutes: Int,
        stepLabel: String,
        nextStepPreview: String,
        actionNote: String = "",
        nextActionNote: String = "",
        dismissMode: DismissMode = DismissMode.ONE_TAP
    ) {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_MAIN_ALARM
            putExtra(EXTRA_PLAN_NAME, planName)
            putExtra(EXTRA_STEP_INDEX, stepIndex)
            putExtra(EXTRA_TOTAL_STEPS, totalSteps)
            putExtra(EXTRA_STEP_DURATION_MINUTES, stepDurationMinutes)
            putExtra(EXTRA_STEP_LABEL, stepLabel)
            putExtra(EXTRA_NEXT_PREVIEW, nextStepPreview)
            putExtra(EXTRA_ACTION_NOTE, actionNote)
            putExtra(EXTRA_NEXT_ACTION_NOTE, nextActionNote)
            putExtra(EXTRA_DISMISS_MODE, dismissMode.name)
            putExtra(EXTRA_IS_TEST, false)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            REQ_MAIN_ALARM,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val showIntent = PendingIntent.getActivity(
            context,
            REQ_SHOW_MAIN,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val info = AlarmManager.AlarmClockInfo(triggerAtMs, showIntent)
        alarmManager.setAlarmClock(info, pi)
    }

    fun scheduleTestAlarm() {
        val triggerAtMs = System.currentTimeMillis() + 3_000L
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_MAIN_ALARM
            putExtra(EXTRA_PLAN_NAME, "试响测试")
            putExtra(EXTRA_STEP_INDEX, 0)
            putExtra(EXTRA_TOTAL_STEPS, 1)
            putExtra(EXTRA_STEP_DURATION_MINUTES, 30)
            putExtra(EXTRA_STEP_LABEL, "锁屏强提醒测试")
            putExtra(EXTRA_NEXT_PREVIEW, "1 小时 · 下一段示例")
            putExtra(EXTRA_ACTION_NOTE, "确认声音、震动与锁屏全屏弹窗均正常工作")
            putExtra(EXTRA_NEXT_ACTION_NOTE, "")
            putExtra(EXTRA_DISMISS_MODE, DismissMode.ONE_TAP.name)
            putExtra(EXTRA_IS_TEST, true)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            REQ_TEST_ALARM,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val showIntent = PendingIntent.getActivity(
            context,
            REQ_SHOW_MAIN,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAtMs, showIntent), pi)
    }

    fun triggerImmediateAlarm(plan: ReminderPlan, state: ActiveRunState) {
        val step = plan.steps.getOrNull(state.currentStepIndex) ?: return
        val nextStep = plan.steps.getOrNull(state.currentStepIndex + 1)
        val stepLabel = step.label.ifBlank { "第 ${state.currentStepIndex + 1} 段" }
        val nextPreview = if (nextStep != null) {
            val nextLabel = nextStep.label.ifBlank { "第 ${state.currentStepIndex + 2} 段" }
            "${DurationFormatter.formatMinutes(nextStep.durationMinutes)} · $nextLabel"
        } else {
            ""
        }
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_MAIN_ALARM
            putExtra(EXTRA_PLAN_NAME, plan.name)
            putExtra(EXTRA_STEP_INDEX, state.currentStepIndex)
            putExtra(EXTRA_TOTAL_STEPS, plan.steps.size)
            putExtra(EXTRA_STEP_DURATION_MINUTES, step.durationMinutes)
            putExtra(EXTRA_STEP_LABEL, stepLabel)
            putExtra(EXTRA_NEXT_PREVIEW, nextPreview)
            putExtra(EXTRA_ACTION_NOTE, step.actionNote)
            putExtra(EXTRA_NEXT_ACTION_NOTE, nextStep?.actionNote.orEmpty())
            putExtra(EXTRA_DISMISS_MODE, plan.dismissMode.name)
            putExtra(EXTRA_IS_TEST, false)
        }
        context.sendBroadcast(intent)
    }

    fun cancelMainAlarm() {
        val pi = PendingIntent.getBroadcast(
            context,
            REQ_MAIN_ALARM,
            Intent(context, AlarmReceiver::class.java).apply { action = ACTION_MAIN_ALARM },
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }

    fun scheduleAntiForget(triggerAtMs: Long) {
        val intent = Intent(context, AntiForgetReceiver::class.java).apply {
            action = ACTION_ANTI_FORGET
        }
        val pi = PendingIntent.getBroadcast(
            context,
            REQ_ANTI_FORGET,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val showIntent = PendingIntent.getActivity(
            context,
            REQ_SHOW_MAIN,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val scheduledAsAlarmClock = runCatching {
            alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAtMs, showIntent), pi)
            true
        }.getOrDefault(false)
        if (scheduledAsAlarmClock) return

        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
        if (canExact) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
        }
    }

    fun cancelAntiForget() {
        val pi = PendingIntent.getBroadcast(
            context,
            REQ_ANTI_FORGET,
            Intent(context, AntiForgetReceiver::class.java).apply { action = ACTION_ANTI_FORGET },
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }

    companion object {
        const val ACTION_MAIN_ALARM = "com.sanx.seqalarm.ACTION_MAIN_ALARM"
        const val ACTION_ANTI_FORGET = "com.sanx.seqalarm.ACTION_ANTI_FORGET"

        const val EXTRA_PLAN_NAME = "extra_plan_name"
        const val EXTRA_STEP_INDEX = "extra_step_index"
        const val EXTRA_TOTAL_STEPS = "extra_total_steps"
        const val EXTRA_STEP_DURATION_MINUTES = "extra_step_duration_minutes"
        const val EXTRA_STEP_LABEL = "extra_step_label"
        const val EXTRA_NEXT_PREVIEW = "extra_next_preview"
        const val EXTRA_ACTION_NOTE = "extra_action_note"
        const val EXTRA_NEXT_ACTION_NOTE = "extra_next_action_note"
        const val EXTRA_DISMISS_MODE = "extra_dismiss_mode"
        const val EXTRA_RING_STARTED_MS = "extra_ring_started_ms"
        const val EXTRA_IS_TEST = "extra_is_test"
        const val EXTRA_IS_ANTI_FORGET = "extra_is_anti_forget"
        const val EXTRA_ANTI_FORGET_TITLE = "extra_anti_forget_title"
        const val EXTRA_ANTI_FORGET_TEXT = "extra_anti_forget_text"
        const val EXTRA_SILENCE_ANTI_FORGET = "extra_silence_anti_forget"

        private const val REQ_MAIN_ALARM = 101
        private const val REQ_ANTI_FORGET = 102
        private const val REQ_TEST_ALARM = 103
        private const val REQ_SHOW_MAIN = 104
    }
}
