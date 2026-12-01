package com.sanx.seqalarm.widget

import android.content.Context
import android.os.SystemClock
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalSize
import androidx.glance.action.Action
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
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.sanx.seqalarm.R
import com.sanx.seqalarm.SeqAlarmApp
import com.sanx.seqalarm.domain.DurationFormatter
import com.sanx.seqalarm.model.ActiveRunState
import com.sanx.seqalarm.model.IntervalStep
import com.sanx.seqalarm.model.ReminderPlan
import com.sanx.seqalarm.model.RunStatus
import com.sanx.seqalarm.ui.MainActivity

class SeqAlarmWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SeqAlarmGlanceWidget()
}

private enum class WidgetLayoutMode {
    COMPACT_2X1,
    WIDE_SLIM,
    COMPACT_2X2,
    EXPANDED
}

class SeqAlarmGlanceWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as SeqAlarmApp
        val initialPlans = app.repository.getPlansSnapshot()
        val initialSelectedId = app.repository.getSelectedPlanIdSnapshot()
        val initialRunState = app.repository.getRunStateSnapshot()

        provideContent {
            val plans by app.repository.plansFlow.collectAsState(initial = initialPlans)
            val selectedId by app.repository.selectedPlanIdFlow.collectAsState(initial = initialSelectedId)
            val runState by app.repository.runStateFlow.collectAsState(initial = initialRunState)

            val plan = if (runState.status != RunStatus.IDLE && runState.planId.isNotBlank()) {
                plans.find { it.id == runState.planId } ?: plans.firstOrNull()
            } else {
                plans.find { it.id == selectedId } ?: plans.firstOrNull()
            }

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
    val layoutMode = when {
        size.width >= 200.dp && size.height >= 120.dp -> WidgetLayoutMode.EXPANDED
        size.width >= 200.dp -> WidgetLayoutMode.WIDE_SLIM
        size.height >= 100.dp -> WidgetLayoutMode.COMPACT_2X2
        else -> WidgetLayoutMode.COMPACT_2X1
    }

    val planName = plan?.name ?: "时序闹钟"
    val steps = plan?.steps.orEmpty()
    val currentIndex = state.currentStepIndex.coerceIn(0, (steps.size - 1).coerceAtLeast(0))
    val currentStep = steps.getOrNull(currentIndex)
    val nextStep = steps.getOrNull(currentIndex + 1)

    val isRinging = state.status == RunStatus.RINGING
    val containerBg = if (isRinging) {
        GlanceTheme.colors.errorContainer
    } else {
        GlanceTheme.colors.widgetBackground
    }
    val titleColor = if (isRinging) GlanceTheme.colors.onErrorContainer else GlanceTheme.colors.onSurface
    val subColor = if (isRinging) GlanceTheme.colors.onErrorContainer else GlanceTheme.colors.onSurfaceVariant
    val amberColor = ColorProvider(Color(0xFFF59E0B))

    val horizontalPad = when (layoutMode) {
        WidgetLayoutMode.COMPACT_2X1, WidgetLayoutMode.COMPACT_2X2 -> 10.dp
        WidgetLayoutMode.WIDE_SLIM, WidgetLayoutMode.EXPANDED -> 12.dp
    }
    val verticalPad = when (layoutMode) {
        WidgetLayoutMode.COMPACT_2X1 -> 6.dp
        WidgetLayoutMode.WIDE_SLIM -> 6.dp
        WidgetLayoutMode.COMPACT_2X2 -> 8.dp
        WidgetLayoutMode.EXPANDED -> 12.dp
    }
    val availableBarWidth = (size.width - horizontalPad * 2).coerceAtLeast(80.dp)

    val rootModifier = GlanceModifier
        .fillMaxSize()
        .background(containerBg)
        .cornerRadius(18.dp)
        .padding(horizontal = horizontalPad, vertical = verticalPad)
        .clickable(actionStartActivity<MainActivity>())

    when (layoutMode) {
        WidgetLayoutMode.COMPACT_2X1 -> {
            Column(
                modifier = rootModifier,
                verticalAlignment = Alignment.CenterVertically,
                horizontalAlignment = Alignment.Start
            ) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = planName,
                        style = TextStyle(color = subColor, fontSize = 11.sp, fontWeight = FontWeight.Medium),
                        maxLines = 1,
                        modifier = GlanceModifier.defaultWeight()
                    )
                    if (steps.isNotEmpty()) {
                        val badge = when (state.status) {
                            RunStatus.IDLE -> "${steps.size}段"
                            RunStatus.COMPLETED -> "完成"
                            else -> "${currentIndex + 1}/${steps.size}"
                        }
                        Spacer(modifier = GlanceModifier.width(4.dp))
                        Text(
                            text = badge,
                            style = TextStyle(color = subColor, fontSize = 11.sp, fontWeight = FontWeight.Medium),
                            maxLines = 1
                        )
                    }
                }
                Spacer(modifier = GlanceModifier.height(4.dp))
                SegmentedProgressBar(
                    context = context,
                    steps = steps,
                    currentIndex = currentIndex,
                    state = state,
                    availableWidth = availableBarWidth,
                    barHeight = 4.dp,
                    amberColor = amberColor
                )
                Spacer(modifier = GlanceModifier.height(4.dp))
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = GlanceModifier.defaultWeight(), contentAlignment = Alignment.CenterStart) {
                        when (state.status) {
                            RunStatus.RUNNING -> ChronometerView(
                                context = context,
                                stepEndTimeMs = state.stepEndTimeMs,
                                textSizeSp = 18f
                            )
                            RunStatus.PAUSED_MANUAL -> Text(
                                text = DurationFormatter.formatCountdown(state.remainingMsWhenPaused),
                                style = TextStyle(color = titleColor, fontSize = 17.sp, fontWeight = FontWeight.Bold),
                                maxLines = 1
                            )
                            RunStatus.WAITING_CONTINUE -> {
                                val nextDur = nextStep?.let { DurationFormatter.formatShortChip(it.durationMinutes) } ?: "下一段"
                                Text(
                                    text = "待确认·$nextDur",
                                    style = TextStyle(color = amberColor, fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                    maxLines = 1
                                )
                            }
                            RunStatus.RINGING -> Text(
                                text = "第${currentIndex + 1}段到点",
                                style = TextStyle(color = titleColor, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                maxLines = 1
                            )
                            RunStatus.IDLE, RunStatus.COMPLETED -> {
                                val first = steps.firstOrNull()
                                val text = if (state.status == RunStatus.COMPLETED) {
                                    "本轮已完成"
                                } else if (first != null) {
                                    "首段 ${DurationFormatter.formatShortChip(first.durationMinutes)}"
                                } else {
                                    "准备就绪"
                                }
                                Text(
                                    text = text,
                                    style = TextStyle(color = titleColor, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    Spacer(modifier = GlanceModifier.width(6.dp))
                    CompactSingleActionPill(status = state.status, pillHeight = 26.dp)
                }
            }
        }

        WidgetLayoutMode.WIDE_SLIM -> {
            Row(
                modifier = rootModifier,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val wideBarWidth = (availableBarWidth - 112.dp).coerceAtLeast(72.dp)
                Column(
                    modifier = GlanceModifier.defaultWeight(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = planName,
                            style = TextStyle(color = subColor, fontSize = 11.sp, fontWeight = FontWeight.Medium),
                            maxLines = 1,
                            modifier = GlanceModifier.defaultWeight()
                        )
                        if (steps.isNotEmpty() && state.status != RunStatus.IDLE && state.status != RunStatus.COMPLETED) {
                            Spacer(modifier = GlanceModifier.width(4.dp))
                            Text(
                                text = "第 ${currentIndex + 1}/${steps.size} 段",
                                style = TextStyle(color = subColor, fontSize = 11.sp),
                                maxLines = 1
                            )
                        }
                    }
                    Spacer(modifier = GlanceModifier.height(3.dp))
                    SegmentedProgressBar(
                        context = context,
                        steps = steps,
                        currentIndex = currentIndex,
                        state = state,
                        availableWidth = wideBarWidth,
                        barHeight = 4.dp,
                        amberColor = amberColor
                    )
                    Spacer(modifier = GlanceModifier.height(3.dp))
                    WideSlimStatusBody(
                        context = context,
                        steps = steps,
                        currentIndex = currentIndex,
                        currentStep = currentStep,
                        nextStep = nextStep,
                        state = state,
                        titleColor = titleColor,
                        subColor = subColor,
                        amberColor = amberColor
                    )
                }
                Spacer(modifier = GlanceModifier.width(8.dp))
                CompactActionRow(status = state.status, pillHeight = 30.dp)
            }
        }

        WidgetLayoutMode.COMPACT_2X2, WidgetLayoutMode.EXPANDED -> {
            val isExpanded = layoutMode == WidgetLayoutMode.EXPANDED
            Column(
                modifier = rootModifier,
                verticalAlignment = Alignment.Top,
                horizontalAlignment = Alignment.Start
            ) {
                Column(
                    modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
                    verticalAlignment = Alignment.Top,
                    horizontalAlignment = Alignment.Start
                ) {
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = planName,
                            style = TextStyle(
                                color = if (isExpanded) titleColor else subColor,
                                fontSize = if (isExpanded) 14.sp else 12.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1,
                            modifier = GlanceModifier.defaultWeight()
                        )
                        if (steps.isNotEmpty()) {
                            val badge = when (state.status) {
                                RunStatus.IDLE -> "共 ${steps.size} 段"
                                RunStatus.COMPLETED -> "已完成"
                                else -> "第 ${currentIndex + 1}/${steps.size} 段"
                            }
                            Spacer(modifier = GlanceModifier.width(4.dp))
                            Text(
                                text = badge,
                                style = TextStyle(color = subColor, fontSize = 11.sp, fontWeight = FontWeight.Medium),
                                maxLines = 1
                            )
                        }
                    }
                    Spacer(modifier = GlanceModifier.height(if (isExpanded) 6.dp else 4.dp))
                    SegmentedProgressBar(
                        context = context,
                        steps = steps,
                        currentIndex = currentIndex,
                        state = state,
                        availableWidth = availableBarWidth,
                        barHeight = if (isExpanded) 6.dp else 5.dp,
                        amberColor = amberColor
                    )
                    Spacer(modifier = GlanceModifier.height(if (isExpanded) 8.dp else 4.dp))
                    TallStatusBody(
                        context = context,
                        plan = plan,
                        steps = steps,
                        currentIndex = currentIndex,
                        currentStep = currentStep,
                        nextStep = nextStep,
                        state = state,
                        isExpanded = isExpanded,
                        titleColor = titleColor,
                        subColor = subColor,
                        amberColor = amberColor
                    )
                }
                Spacer(modifier = GlanceModifier.height(6.dp))
                FullActionRow(
                    status = state.status,
                    modifier = GlanceModifier.fillMaxWidth().height(32.dp)
                )
            }
        }
    }
}

private fun computeSegmentWidths(
    steps: List<IntervalStep>,
    availableWidth: Dp,
    gap: Dp = 2.dp,
    minWidth: Dp = 8.dp
): List<Dp> {
    if (steps.isEmpty()) return emptyList()
    if (steps.size == 1) return listOf(availableWidth)
    val n = steps.size
    val totalGap = gap * (n - 1)
    val usable = (availableWidth - totalGap).coerceAtLeast(minWidth * n)
    val effectiveMin = minWidth.coerceAtMost(usable / n)
    val distributable = (usable - effectiveMin * n).coerceAtLeast(0.dp)
    val totalDuration = steps.sumOf { it.durationMinutes.coerceAtLeast(1) }.toFloat().coerceAtLeast(1f)
    return steps.map { step ->
        val share = step.durationMinutes.coerceAtLeast(1) / totalDuration
        effectiveMin + distributable * share
    }
}

@Composable
private fun SegmentedProgressBar(
    context: Context,
    steps: List<IntervalStep>,
    currentIndex: Int,
    state: ActiveRunState,
    availableWidth: Dp,
    barHeight: Dp,
    amberColor: ColorProvider
) {
    if (steps.isEmpty()) return
    val widths = computeSegmentWidths(steps = steps, availableWidth = availableWidth)
    val cornerRadius = barHeight / 2

    Row(
        modifier = GlanceModifier.fillMaxWidth().height(barHeight),
        verticalAlignment = Alignment.CenterVertically
    ) {
        steps.forEachIndexed { index, step ->
            val segWidth = widths[index]
            val isCurrentRunningOrPaused = index == currentIndex &&
                (state.status == RunStatus.RUNNING || state.status == RunStatus.PAUSED_MANUAL)

            if (isCurrentRunningOrPaused) {
                val totalMs = step.durationMinutes.coerceAtLeast(1) * 60_000L
                val remainingMs = if (state.status == RunStatus.RUNNING) {
                    (state.stepEndTimeMs - System.currentTimeMillis()).coerceIn(0L, totalMs)
                } else {
                    state.remainingMsWhenPaused.coerceIn(0L, totalMs)
                }
                val fraction = ((totalMs - remainingMs).toFloat() / totalMs.toFloat()).coerceIn(0.05f, 1f)
                val progressInt = (fraction * 1000f).toInt().coerceIn(50, 1000)
                val layoutRes = if (state.status == RunStatus.RUNNING) {
                    R.layout.widget_segment_progress
                } else {
                    R.layout.widget_segment_progress_paused
                }
                val remoteViews = RemoteViews(context.packageName, layoutRes).apply {
                    setProgressBar(R.id.widget_segment_progress, 1000, progressInt, false)
                }
                Box(modifier = GlanceModifier.width(segWidth).height(barHeight)) {
                    AndroidRemoteViews(
                        remoteViews = remoteViews,
                        modifier = GlanceModifier.fillMaxSize()
                    )
                }
            } else {
                val segmentColor = when {
                    state.status == RunStatus.COMPLETED || (state.status != RunStatus.IDLE && index < currentIndex) -> GlanceTheme.colors.primary
                    index == currentIndex && state.status == RunStatus.WAITING_CONTINUE -> amberColor
                    index == currentIndex && state.status == RunStatus.RINGING -> GlanceTheme.colors.error
                    else -> GlanceTheme.colors.surfaceVariant
                }
                Box(
                    modifier = GlanceModifier
                        .width(segWidth)
                        .height(barHeight)
                        .background(segmentColor)
                        .cornerRadius(cornerRadius)
                ) {}
            }

            if (index < steps.lastIndex) {
                Spacer(modifier = GlanceModifier.width(2.dp))
            }
        }
    }
}

@Composable
private fun WideSlimStatusBody(
    context: Context,
    steps: List<IntervalStep>,
    currentIndex: Int,
    currentStep: IntervalStep?,
    nextStep: IntervalStep?,
    state: ActiveRunState,
    titleColor: ColorProvider,
    subColor: ColorProvider,
    amberColor: ColorProvider
) {
    when (state.status) {
        RunStatus.RUNNING -> {
            Row(
                modifier = GlanceModifier.fillMaxWidth().height(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = GlanceModifier.height(24.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    ChronometerView(context = context, stepEndTimeMs = state.stepEndTimeMs, textSizeSp = 17f)
                }
                Spacer(modifier = GlanceModifier.width(6.dp))
                val stepLabel = currentStep?.label?.ifBlank { "第 ${currentIndex + 1} 段" } ?: ""
                Text(
                    text = stepLabel,
                    style = TextStyle(color = subColor, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                    maxLines = 1
                )
            }
        }
        RunStatus.PAUSED_MANUAL -> {
            Text(
                text = "已暂停 · ${DurationFormatter.formatCountdown(state.remainingMsWhenPaused)}",
                style = TextStyle(color = titleColor, fontSize = 14.sp, fontWeight = FontWeight.Bold),
                maxLines = 1
            )
        }
        RunStatus.WAITING_CONTINUE -> {
            val nextLabel = nextStep?.label?.ifBlank { "第 ${currentIndex + 2} 段" } ?: "下一段"
            val nextDur = nextStep?.let { DurationFormatter.formatMinutes(it.durationMinutes) } ?: ""
            Text(
                text = "等待确认继续 · 下段 $nextDur $nextLabel",
                style = TextStyle(color = amberColor, fontSize = 12.sp, fontWeight = FontWeight.Bold),
                maxLines = 1
            )
        }
        RunStatus.RINGING -> {
            val note = currentStep?.actionNote?.ifBlank { currentStep.label } ?: "请确认"
            Text(
                text = "第 ${currentIndex + 1} 段已到点 · $note",
                style = TextStyle(color = titleColor, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                maxLines = 1
            )
        }
        RunStatus.IDLE, RunStatus.COMPLETED -> {
            val first = steps.firstOrNull()
            val firstText = if (first != null) {
                val label = first.label.ifBlank { "第 1 段" }
                "首段：$label ${DurationFormatter.formatMinutes(first.durationMinutes)} · 共 ${steps.size} 段"
            } else {
                "准备就绪"
            }
            Text(
                text = if (state.status == RunStatus.COMPLETED) "本轮已完成 · 可重新启动" else firstText,
                style = TextStyle(color = titleColor, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun TallStatusBody(
    context: Context,
    plan: ReminderPlan?,
    steps: List<IntervalStep>,
    currentIndex: Int,
    currentStep: IntervalStep?,
    nextStep: IntervalStep?,
    state: ActiveRunState,
    isExpanded: Boolean,
    titleColor: ColorProvider,
    subColor: ColorProvider,
    amberColor: ColorProvider
) {
    val chronoSizeSp = if (isExpanded) 24f else 20f
    when (state.status) {
        RunStatus.RUNNING -> {
            val stepLabel = currentStep?.label?.ifBlank { "第 ${currentIndex + 1} 段" } ?: "计时中"
            Text(
                text = stepLabel,
                style = TextStyle(color = titleColor, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                maxLines = 1
            )
            ChronometerView(context = context, stepEndTimeMs = state.stepEndTimeMs, textSizeSp = chronoSizeSp)
            if (isExpanded && !currentStep?.actionNote.isNullOrBlank()) {
                Spacer(modifier = GlanceModifier.height(2.dp))
                Text(
                    text = "备注：${currentStep?.actionNote}",
                    style = TextStyle(color = subColor, fontSize = 12.sp),
                    maxLines = 1
                )
            }
        }
        RunStatus.PAUSED_MANUAL -> {
            Text(
                text = "已暂停",
                style = TextStyle(color = GlanceTheme.colors.secondary, fontSize = 12.sp, fontWeight = FontWeight.Bold),
                maxLines = 1
            )
            Text(
                text = DurationFormatter.formatCountdown(state.remainingMsWhenPaused),
                style = TextStyle(color = titleColor, fontSize = if (isExpanded) 24.sp else 20.sp, fontWeight = FontWeight.Bold),
                maxLines = 1
            )
        }
        RunStatus.WAITING_CONTINUE -> {
            val nextLabel = nextStep?.label?.ifBlank { "第 ${currentIndex + 2} 段" } ?: "下一段"
            val nextDur = nextStep?.let { DurationFormatter.formatMinutes(it.durationMinutes) } ?: ""
            Text(
                text = "等待确认继续",
                style = TextStyle(color = amberColor, fontSize = 14.sp, fontWeight = FontWeight.Bold),
                maxLines = 1
            )
            Text(
                text = "下一段：$nextDur · $nextLabel",
                style = TextStyle(color = subColor, fontSize = 12.sp),
                maxLines = if (isExpanded) 2 else 1
            )
        }
        RunStatus.RINGING -> {
            Text(
                text = "第 ${currentIndex + 1} 段已到点",
                style = TextStyle(color = titleColor, fontSize = 15.sp, fontWeight = FontWeight.Bold),
                maxLines = 1
            )
            val note = currentStep?.actionNote?.ifBlank { currentStep.label }.orEmpty()
            if (note.isNotBlank()) {
                Text(
                    text = note,
                    style = TextStyle(color = subColor, fontSize = 12.sp),
                    maxLines = if (isExpanded) 2 else 1
                )
            }
        }
        RunStatus.IDLE, RunStatus.COMPLETED -> {
            val first = steps.firstOrNull()
            val summary = if (first != null) {
                val firstLabel = first.label.ifBlank { "第 1 段" }
                "首段：$firstLabel ${DurationFormatter.formatMinutes(first.durationMinutes)} · 共 ${DurationFormatter.formatMinutes(plan?.totalMinutes ?: 0)}"
            } else {
                "点击一键启动"
            }
            Text(
                text = if (state.status == RunStatus.COMPLETED) "本轮已完成" else summary,
                style = TextStyle(color = titleColor, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                maxLines = 2
            )
            if (isExpanded && steps.size > 1) {
                Spacer(modifier = GlanceModifier.height(4.dp))
                val previewChips = steps.take(3).joinToString(" → ") { step ->
                    val name = step.label.ifBlank { "段" }
                    "$name ${DurationFormatter.formatShortChip(step.durationMinutes)}"
                }
                Text(
                    text = previewChips,
                    style = TextStyle(color = subColor, fontSize = 11.sp),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun ChronometerView(context: Context, stepEndTimeMs: Long, textSizeSp: Float) {
    val remaining = (stepEndTimeMs - System.currentTimeMillis()).coerceAtLeast(0L)
    val base = SystemClock.elapsedRealtime() + remaining
    val remoteViews = RemoteViews(context.packageName, R.layout.widget_chronometer).apply {
        setChronometer(R.id.widget_chronometer, base, null, true)
        setTextViewTextSize(R.id.widget_chronometer, TypedValue.COMPLEX_UNIT_SP, textSizeSp)
    }
    AndroidRemoteViews(remoteViews = remoteViews)
}

@Composable
private fun ActionPill(
    text: String,
    action: Action,
    modifier: GlanceModifier = GlanceModifier,
    pillHeight: Dp = 30.dp,
    bgColor: ColorProvider = GlanceTheme.colors.primary,
    fgColor: ColorProvider = GlanceTheme.colors.onPrimary
) {
    Box(
        modifier = modifier
            .height(pillHeight)
            .background(bgColor)
            .cornerRadius(pillHeight / 2)
            .padding(horizontal = 10.dp)
            .clickable(action),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = TextStyle(color = fgColor, fontSize = 11.sp, fontWeight = FontWeight.Bold),
            maxLines = 1
        )
    }
}

@Composable
private fun CompactSingleActionPill(status: RunStatus, pillHeight: Dp = 26.dp) {
    when (status) {
        RunStatus.RUNNING -> ActionPill("暂停", actionRunCallback<PauseActionCallback>(), pillHeight = pillHeight)
        RunStatus.PAUSED_MANUAL -> ActionPill("继续", actionRunCallback<ResumeActionCallback>(), pillHeight = pillHeight)
        RunStatus.WAITING_CONTINUE -> ActionPill("下一段", actionRunCallback<ContinueNextActionCallback>(), pillHeight = pillHeight)
        RunStatus.RINGING -> ActionPill(
            text = "知道了",
            action = actionRunCallback<AcknowledgeActionCallback>(),
            pillHeight = pillHeight,
            bgColor = GlanceTheme.colors.error,
            fgColor = GlanceTheme.colors.onError
        )
        RunStatus.IDLE, RunStatus.COMPLETED -> ActionPill("启动", actionRunCallback<StartPlanActionCallback>(), pillHeight = pillHeight)
    }
}

@Composable
private fun CompactActionRow(status: RunStatus, pillHeight: Dp = 30.dp) {
    when (status) {
        RunStatus.RUNNING -> Row(verticalAlignment = Alignment.CenterVertically) {
            ActionPill(
                text = "+5m",
                action = actionRunCallback<ExtendSegmentActionCallback>(),
                pillHeight = pillHeight,
                bgColor = GlanceTheme.colors.secondaryContainer,
                fgColor = GlanceTheme.colors.onSecondaryContainer
            )
            Spacer(modifier = GlanceModifier.width(6.dp))
            ActionPill("暂停", actionRunCallback<PauseActionCallback>(), pillHeight = pillHeight)
        }
        RunStatus.PAUSED_MANUAL -> Row(verticalAlignment = Alignment.CenterVertically) {
            ActionPill("继续", actionRunCallback<ResumeActionCallback>(), pillHeight = pillHeight)
            Spacer(modifier = GlanceModifier.width(6.dp))
            ActionPill(
                text = "重置",
                action = actionRunCallback<CancelActionCallback>(),
                pillHeight = pillHeight,
                bgColor = GlanceTheme.colors.secondaryContainer,
                fgColor = GlanceTheme.colors.onSecondaryContainer
            )
        }
        RunStatus.WAITING_CONTINUE -> ActionPill("继续下一段", actionRunCallback<ContinueNextActionCallback>(), pillHeight = pillHeight)
        RunStatus.RINGING -> ActionPill(
            text = "知道了",
            action = actionRunCallback<AcknowledgeActionCallback>(),
            pillHeight = pillHeight,
            bgColor = GlanceTheme.colors.error,
            fgColor = GlanceTheme.colors.onError
        )
        RunStatus.IDLE, RunStatus.COMPLETED -> ActionPill("一键启动", actionRunCallback<StartPlanActionCallback>(), pillHeight = pillHeight)
    }
}

@Composable
private fun FullActionRow(
    status: RunStatus,
    modifier: GlanceModifier = GlanceModifier
) {
    when (status) {
        RunStatus.RUNNING -> {
            Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
                ActionPill(
                    text = "+5m",
                    action = actionRunCallback<ExtendSegmentActionCallback>(),
                    modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                    pillHeight = 32.dp,
                    bgColor = GlanceTheme.colors.secondaryContainer,
                    fgColor = GlanceTheme.colors.onSecondaryContainer
                )
                Spacer(modifier = GlanceModifier.width(6.dp))
                ActionPill(
                    text = "暂停",
                    action = actionRunCallback<PauseActionCallback>(),
                    modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                    pillHeight = 32.dp
                )
            }
        }
        RunStatus.PAUSED_MANUAL -> {
            Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
                ActionPill(
                    text = "继续",
                    action = actionRunCallback<ResumeActionCallback>(),
                    modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                    pillHeight = 32.dp
                )
                Spacer(modifier = GlanceModifier.width(6.dp))
                ActionPill(
                    text = "重置",
                    action = actionRunCallback<CancelActionCallback>(),
                    modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                    pillHeight = 32.dp,
                    bgColor = GlanceTheme.colors.secondaryContainer,
                    fgColor = GlanceTheme.colors.onSecondaryContainer
                )
            }
        }
        RunStatus.WAITING_CONTINUE -> {
            ActionPill(
                text = "继续下一段",
                action = actionRunCallback<ContinueNextActionCallback>(),
                modifier = modifier,
                pillHeight = 32.dp
            )
        }
        RunStatus.RINGING -> {
            ActionPill(
                text = "知道了",
                action = actionRunCallback<AcknowledgeActionCallback>(),
                modifier = modifier,
                pillHeight = 32.dp,
                bgColor = GlanceTheme.colors.error,
                fgColor = GlanceTheme.colors.onError
            )
        }
        RunStatus.IDLE, RunStatus.COMPLETED -> {
            ActionPill(
                text = "一键启动",
                action = actionRunCallback<StartPlanActionCallback>(),
                modifier = modifier,
                pillHeight = 32.dp
            )
        }
    }
}

class ExtendSegmentActionCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val app = context.applicationContext as SeqAlarmApp
        app.timerController.extendCurrentStep(5 * 60_000L)
    }
}

class PauseActionCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val app = context.applicationContext as SeqAlarmApp
        app.timerController.pauseCurrentStep()
    }
}

class ResumeActionCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val app = context.applicationContext as SeqAlarmApp
        app.timerController.resumeCurrentStep()
    }
}

class CancelActionCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val app = context.applicationContext as SeqAlarmApp
        app.timerController.cancelRun()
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
