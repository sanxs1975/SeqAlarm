package com.sanx.seqalarm.widget

import android.content.Context
import android.os.SystemClock
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.Button
import androidx.glance.ButtonDefaults
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.sanx.seqalarm.R
import com.sanx.seqalarm.SeqAlarmApp
import com.sanx.seqalarm.domain.DurationFormatter
import com.sanx.seqalarm.model.ActiveRunState
import com.sanx.seqalarm.model.ReminderPlan
import com.sanx.seqalarm.model.RunStatus
import com.sanx.seqalarm.ui.MainActivity

class SeqAlarmWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SeqAlarmGlanceWidget()
}

class SeqAlarmGlanceWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(COMPACT_SIZE, WIDE_SIZE)
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as SeqAlarmApp
        val plans = app.repository.getPlansSnapshot()
        val selectedId = app.repository.getSelectedPlanIdSnapshot()
        val runState = app.repository.getRunStateSnapshot()
        val plan = if (runState.status != RunStatus.IDLE && runState.planId.isNotBlank()) {
            plans.find { it.id == runState.planId } ?: plans.firstOrNull()
        } else {
            plans.find { it.id == selectedId } ?: plans.firstOrNull()
        }

        provideContent {
            GlanceTheme {
                WidgetContent(
                    context = context,
                    plan = plan,
                    state = runState
                )
            }
        }
    }

    companion object {
        private val COMPACT_SIZE = DpSize(110.dp, 110.dp)
        private val WIDE_SIZE = DpSize(240.dp, 72.dp)

        suspend fun requestUpdate(context: Context) {
            runCatching {
                SeqAlarmGlanceWidget().updateAll(context)
            }
        }
    }
}

@Composable
private fun WidgetContent(
    context: Context,
    plan: ReminderPlan?,
    state: ActiveRunState
) {
    val size = LocalSize.current
    val isWide = size.width >= 210.dp && size.height < 140.dp

    val planName = plan?.name ?: "时序闹钟"
    val steps = plan?.steps.orEmpty()
    val currentIndex = state.currentStepIndex.coerceIn(0, (steps.size - 1).coerceAtLeast(0))
    val currentStep = steps.getOrNull(currentIndex)
    val nextStep = steps.getOrNull(currentIndex + 1)

    val containerBg = GlanceTheme.colors.widgetBackground
    val titleColor = GlanceTheme.colors.onSurface
    val subColor = GlanceTheme.colors.onSurfaceVariant

    val rootModifier = GlanceModifier
        .fillMaxSize()
        .background(containerBg)
        .cornerRadius(20.dp)
        .padding(12.dp)
        .clickable(actionStartActivity<MainActivity>())

    if (isWide) {
        Row(
            modifier = rootModifier,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = planName,
                    style = TextStyle(color = subColor, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                    maxLines = 1
                )
                Spacer(modifier = GlanceModifier.height(2.dp))
                when (state.status) {
                    RunStatus.RUNNING -> {
                        val stepLabel = currentStep?.label?.ifBlank { "第 ${currentIndex + 1} 段" } ?: "计时中"
                        Text(
                            text = "${currentIndex + 1}/${steps.size} · $stepLabel",
                            style = TextStyle(color = titleColor, fontSize = 13.sp, fontWeight = FontWeight.Medium),
                            maxLines = 1
                        )
                        ChronometerView(context = context, stepEndTimeMs = state.stepEndTimeMs)
                    }
                    RunStatus.WAITING_CONTINUE -> {
                        val nextLabel = nextStep?.label?.ifBlank { "第 ${currentIndex + 2} 段" } ?: "下一段"
                        val nextDur = nextStep?.let { DurationFormatter.formatMinutes(it.durationMinutes) } ?: ""
                        Text(
                            text = "已暂停等待继续",
                            style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 14.sp, fontWeight = FontWeight.Bold),
                            maxLines = 1
                        )
                        Text(
                            text = "下一段：$nextDur · $nextLabel",
                            style = TextStyle(color = subColor, fontSize = 12.sp),
                            maxLines = 1
                        )
                    }
                    RunStatus.RINGING -> {
                        Text(
                            text = "正点强提醒响铃中",
                            style = TextStyle(color = GlanceTheme.colors.error, fontSize = 15.sp, fontWeight = FontWeight.Bold),
                            maxLines = 1
                        )
                    }
                    RunStatus.PAUSED_MANUAL -> {
                        Text(
                            text = "已手动暂停 · ${DurationFormatter.formatCountdown(state.remainingMsWhenPaused)}",
                            style = TextStyle(color = titleColor, fontSize = 14.sp, fontWeight = FontWeight.Medium),
                            maxLines = 1
                        )
                    }
                    RunStatus.IDLE, RunStatus.COMPLETED -> {
                        val totalText = plan?.let { "${it.steps.size} 段 · ${DurationFormatter.formatMinutes(it.totalMinutes)}" } ?: ""
                        Text(
                            text = if (state.status == RunStatus.COMPLETED) "本轮已完成" else "准备就绪",
                            style = TextStyle(color = titleColor, fontSize = 14.sp, fontWeight = FontWeight.Bold),
                            maxLines = 1
                        )
                        if (totalText.isNotBlank()) {
                            Text(
                                text = totalText,
                                style = TextStyle(color = subColor, fontSize = 12.sp),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
            Spacer(modifier = GlanceModifier.width(8.dp))
            WidgetActionButton(state.status)
        }
    } else {
        Column(
            modifier = rootModifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = planName,
                style = TextStyle(color = subColor, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                maxLines = 1
            )
            Spacer(modifier = GlanceModifier.height(4.dp))
            when (state.status) {
                RunStatus.RUNNING -> {
                    val stepLabel = currentStep?.label?.ifBlank { "第 ${currentIndex + 1} 段" } ?: "计时中"
                    Text(
                        text = "${currentIndex + 1}/${steps.size} · $stepLabel",
                        style = TextStyle(color = titleColor, fontSize = 12.sp),
                        maxLines = 1
                    )
                    Spacer(modifier = GlanceModifier.height(2.dp))
                    ChronometerView(context = context, stepEndTimeMs = state.stepEndTimeMs)
                }
                RunStatus.WAITING_CONTINUE -> {
                    val nextDur = nextStep?.let { DurationFormatter.formatMinutes(it.durationMinutes) } ?: "下一段"
                    Text(
                        text = "等待继续",
                        style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 16.sp, fontWeight = FontWeight.Bold),
                        maxLines = 1
                    )
                    Text(
                        text = "下段 $nextDur",
                        style = TextStyle(color = subColor, fontSize = 12.sp),
                        maxLines = 1
                    )
                }
                RunStatus.RINGING -> {
                    Text(
                        text = "到点响铃中",
                        style = TextStyle(color = GlanceTheme.colors.error, fontSize = 16.sp, fontWeight = FontWeight.Bold),
                        maxLines = 1
                    )
                }
                RunStatus.PAUSED_MANUAL -> {
                    Text(
                        text = DurationFormatter.formatCountdown(state.remainingMsWhenPaused),
                        style = TextStyle(color = titleColor, fontSize = 18.sp, fontWeight = FontWeight.Bold),
                        maxLines = 1
                    )
                    Text(
                        text = "已手动暂停",
                        style = TextStyle(color = subColor, fontSize = 12.sp),
                        maxLines = 1
                    )
                }
                RunStatus.IDLE, RunStatus.COMPLETED -> {
                    Text(
                        text = if (state.status == RunStatus.COMPLETED) "本轮已完成" else "准备就绪",
                        style = TextStyle(color = titleColor, fontSize = 16.sp, fontWeight = FontWeight.Bold),
                        maxLines = 1
                    )
                    val totalText = plan?.let { "${it.steps.size} 段 · ${DurationFormatter.formatMinutes(it.totalMinutes)}" } ?: ""
                    if (totalText.isNotBlank()) {
                        Text(
                            text = totalText,
                            style = TextStyle(color = subColor, fontSize = 12.sp),
                            maxLines = 1
                        )
                    }
                }
            }
            Spacer(modifier = GlanceModifier.height(8.dp))
            WidgetActionButton(state.status, modifier = GlanceModifier.fillMaxWidth())
        }
    }
}

@Composable
private fun ChronometerView(context: Context, stepEndTimeMs: Long) {
    val base = SystemClock.elapsedRealtime() + (stepEndTimeMs - System.currentTimeMillis())
    val remoteViews = RemoteViews(context.packageName, R.layout.widget_chronometer).apply {
        setChronometer(R.id.widget_chronometer, base, null, true)
    }
    AndroidRemoteViews(remoteViews = remoteViews)
}

@Composable
private fun WidgetActionButton(
    status: RunStatus,
    modifier: GlanceModifier = GlanceModifier
) {
    when (status) {
        RunStatus.RUNNING -> Button(
            text = "+5m",
            onClick = actionRunCallback<ExtendSegmentActionCallback>(),
            modifier = modifier
        )
        RunStatus.PAUSED_MANUAL -> Button(
            text = "恢复",
            onClick = actionRunCallback<ResumeActionCallback>(),
            modifier = modifier
        )
        RunStatus.WAITING_CONTINUE -> Button(
            text = "继续下一段",
            onClick = actionRunCallback<ContinueNextActionCallback>(),
            colors = ButtonDefaults.buttonColors(
                backgroundColor = GlanceTheme.colors.primary,
                contentColor = GlanceTheme.colors.onPrimary
            ),
            modifier = modifier
        )
        RunStatus.RINGING -> Button(
            text = "知道了",
            onClick = actionRunCallback<AcknowledgeActionCallback>(),
            colors = ButtonDefaults.buttonColors(
                backgroundColor = GlanceTheme.colors.error,
                contentColor = GlanceTheme.colors.onError
            ),
            modifier = modifier
        )
        RunStatus.IDLE, RunStatus.COMPLETED -> Button(
            text = "一键启动",
            onClick = actionRunCallback<StartPlanActionCallback>(),
            modifier = modifier
        )
    }
}

class ExtendSegmentActionCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val app = context.applicationContext as SeqAlarmApp
        app.timerController.extendCurrentStep(5 * 60_000L)
    }
}

class ResumeActionCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val app = context.applicationContext as SeqAlarmApp
        app.timerController.resumeCurrentStep()
    }
}

class ContinueNextActionCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val app = context.applicationContext as SeqAlarmApp
        app.timerController.continueNextStep()
    }
}

class AcknowledgeActionCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val app = context.applicationContext as SeqAlarmApp
        app.timerController.acknowledgeAlarm()
    }
}

class StartPlanActionCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val app = context.applicationContext as SeqAlarmApp
        val selectedId = app.repository.getSelectedPlanIdSnapshot()
        app.timerController.startPlan(selectedId)
    }
}
