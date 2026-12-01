package com.sanx.seqalarm.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sanx.seqalarm.domain.DurationFormatter
import com.sanx.seqalarm.model.ActiveRunState
import com.sanx.seqalarm.model.AppSettings
import com.sanx.seqalarm.model.IntervalStep
import com.sanx.seqalarm.model.ReminderPlan
import com.sanx.seqalarm.model.RunStatus
import com.sanx.seqalarm.ui.theme.LocalSeqAlarmExtras
import kotlinx.coroutines.delay

@Composable
fun MainScreen(
    plan: ReminderPlan,
    runState: ActiveRunState,
    settings: AppSettings,
    hasMissingPermission: Boolean,
    onOpenPlans: () -> Unit,
    onEditCurrentPlan: () -> Unit,
    onOpenSettings: () -> Unit,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onSkip: () -> Unit,
    onAcknowledge: () -> Unit,
    onContinueNext: () -> Unit,
    onCancelRun: () -> Unit
) {
    val isActivePlanRunning = runState.planId == plan.id && runState.status != RunStatus.IDLE
    val effectiveStatus = if (isActivePlanRunning) runState.status else RunStatus.IDLE
    val currentIndex = if (isActivePlanRunning) {
        runState.currentStepIndex.coerceIn(0, (plan.steps.size - 1).coerceAtLeast(0))
    } else {
        0
    }

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(effectiveStatus, runState.stepEndTimeMs) {
        nowMs = System.currentTimeMillis()
        while (effectiveStatus == RunStatus.RUNNING) {
            delay(500L)
            nowMs = System.currentTimeMillis()
        }
    }

    val currentStep = plan.steps.getOrNull(currentIndex)
    val nextStep = plan.steps.getOrNull(currentIndex + 1)
    val totalStepMs = (currentStep?.durationMinutes ?: 30).coerceAtLeast(1) * 60_000L

    val remainingMs = when (effectiveStatus) {
        RunStatus.RUNNING -> (runState.stepEndTimeMs - nowMs).coerceAtLeast(0L)
        RunStatus.PAUSED_MANUAL -> runState.remainingMsWhenPaused.coerceAtLeast(0L)
        RunStatus.IDLE -> totalStepMs
        RunStatus.RINGING -> 0L
        RunStatus.WAITING_CONTINUE -> (nextStep?.durationMinutes ?: 0) * 60_000L
        RunStatus.COMPLETED -> 0L
    }

    val progress = when (effectiveStatus) {
        RunStatus.IDLE -> 1f
        RunStatus.RUNNING, RunStatus.PAUSED_MANUAL -> (remainingMs.toFloat() / totalStepMs.toFloat()).coerceIn(0f, 1f)
        RunStatus.RINGING, RunStatus.WAITING_CONTINUE, RunStatus.COMPLETED -> 0f
    }

    val extras = LocalSeqAlarmExtras.current

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 20.dp)
        ) {
            // Level 4: Lightweight Top Bar
            TopHeaderBar(
                planName = plan.name,
                stepCount = plan.steps.size,
                totalMinutes = plan.totalMinutes,
                canEdit = effectiveStatus == RunStatus.IDLE || effectiveStatus == RunStatus.COMPLETED,
                hasMissingPermission = hasMissingPermission,
                onOpenPlans = onOpenPlans,
                onEditPlan = onEditCurrentPlan,
                onOpenSettings = onOpenSettings
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Level 1: Hero Status Card
            HeroTimerCard(
                plan = plan,
                status = effectiveStatus,
                currentIndex = currentIndex,
                remainingMs = remainingMs,
                progress = progress,
                settings = settings,
                waitingSinceMs = runState.waitingSinceMs
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Level 2: Primary Action Bar
            PrimaryActionSection(
                status = effectiveStatus,
                nextStep = nextStep,
                onStart = onStart,
                onPause = onPause,
                onResume = onResume,
                onSkip = onSkip,
                onAcknowledge = onAcknowledge,
                onContinueNext = onContinueNext,
                onCancelRun = onCancelRun
            )

            Spacer(modifier = Modifier.height(20.dp))

            // Level 3: Sequence Timeline Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "提醒序列（${plan.steps.size} 段 · 共 ${DurationFormatter.formatMinutes(plan.totalMinutes)}）",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (effectiveStatus == RunStatus.IDLE || effectiveStatus == RunStatus.COMPLETED) {
                    TextButton(onClick = onEditCurrentPlan) {
                        Text("编辑")
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Level 3: Sequence Timeline List
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(plan.steps, key = { _, step -> step.id }) { index, step ->
                    val completedAt = if (isActivePlanRunning) runState.completedStepTimesMs[index] else null
                    val isCurrent = isActivePlanRunning &&
                        effectiveStatus != RunStatus.COMPLETED &&
                        index == currentIndex
                    val isWaitingNext = effectiveStatus == RunStatus.WAITING_CONTINUE && index == currentIndex + 1

                    TimelineStepRow(
                        index = index,
                        total = plan.steps.size,
                        step = step,
                        isCompleted = completedAt != null,
                        completedAtMs = completedAt,
                        isCurrent = isCurrent,
                        isWaitingNext = isWaitingNext,
                        status = effectiveStatus,
                        borderColor = extras.cardBorder,
                        waitingAccent = extras.waitingAccent,
                        successAccent = extras.successAccent
                    )
                }
            }
        }
    }
}

@Composable
private fun TopHeaderBar(
    planName: String,
    stepCount: Int,
    totalMinutes: Int,
    canEdit: Boolean,
    hasMissingPermission: Boolean,
    onOpenPlans: () -> Unit,
    onEditPlan: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, LocalSeqAlarmExtras.current.cardBorder),
            modifier = Modifier
                .weight(1f, fill = false)
                .clip(RoundedCornerShape(999.dp))
                .clickable(onClick = onOpenPlans)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = planName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "${stepCount}段·${DurationFormatter.formatShortChip(totalMinutes)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "切换方案",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            if (canEdit) {
                IconButton(onClick = onEditPlan) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "编辑当前方案",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Box {
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "设置与权限自检",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (hasMissingPermission) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 10.dp, end = 10.dp)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(LocalSeqAlarmExtras.current.waitingAccent)
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroTimerCard(
    plan: ReminderPlan,
    status: RunStatus,
    currentIndex: Int,
    remainingMs: Long,
    progress: Float,
    settings: AppSettings,
    waitingSinceMs: Long
) {
    val extras = LocalSeqAlarmExtras.current
    val isWaiting = status == RunStatus.WAITING_CONTINUE
    val containerColor by animateColorAsState(
        targetValue = if (isWaiting) extras.waitingContainer else MaterialTheme.colorScheme.surface,
        label = "heroBg"
    )

    val currentStep = plan.steps.getOrNull(currentIndex)
    val nextStep = plan.steps.getOrNull(currentIndex + 1)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = containerColor,
        border = BorderStroke(
            width = 1.dp,
            color = if (isWaiting) extras.waitingAccent.copy(alpha = 0.45f) else extras.cardBorder
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val badgeText = when (status) {
                RunStatus.IDLE -> "准备就绪"
                RunStatus.RUNNING -> "计时进行中 · 第 ${currentIndex + 1}/${plan.steps.size} 段"
                RunStatus.PAUSED_MANUAL -> "已手动暂停 · 第 ${currentIndex + 1}/${plan.steps.size} 段"
                RunStatus.RINGING -> "正点强提醒响铃中"
                RunStatus.WAITING_CONTINUE -> "第 ${currentIndex + 1} 段已完成 · 计时已暂停"
                RunStatus.COMPLETED -> "本轮 ${plan.steps.size} 段已全部完成"
            }

            val badgeBg = when (status) {
                RunStatus.WAITING_CONTINUE -> extras.waitingAccent.copy(alpha = 0.16f)
                RunStatus.RUNNING -> MaterialTheme.colorScheme.primaryContainer
                RunStatus.COMPLETED -> extras.successAccent.copy(alpha = 0.16f)
                RunStatus.RINGING -> MaterialTheme.colorScheme.error.copy(alpha = 0.16f)
                else -> MaterialTheme.colorScheme.surfaceVariant
            }

            val badgeFg = when (status) {
                RunStatus.WAITING_CONTINUE -> extras.onWaitingContainer
                RunStatus.RUNNING -> MaterialTheme.colorScheme.onPrimaryContainer
                RunStatus.COMPLETED -> extras.successAccent
                RunStatus.RINGING -> MaterialTheme.colorScheme.error
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = badgeBg
            ) {
                Text(
                    text = badgeText,
                    color = badgeFg,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            if (isWaiting && nextStep != null) {
                Text(
                    text = "等待你点击「继续」",
                    style = MaterialTheme.typography.headlineMedium,
                    color = extras.onWaitingContainer
                )
                Spacer(modifier = Modifier.height(8.dp))
                val nextLabel = nextStep.label.ifBlank { "第 ${currentIndex + 2} 段" }
                Text(
                    text = "下一段：${DurationFormatter.formatMinutes(nextStep.durationMinutes)} · $nextLabel",
                    style = MaterialTheme.typography.titleMedium,
                    color = extras.onWaitingContainer.copy(alpha = 0.9f)
                )
                Spacer(modifier = Modifier.height(10.dp))
                val antiForgetText = if (settings.antiForgetEnabled) {
                    val since = if (waitingSinceMs > 0) "（${DurationFormatter.formatClockTime(waitingSinceMs)} 起）" else ""
                    "防遗忘已开启：每 ${settings.antiForgetIntervalMinutes} 分钟提醒$since"
                } else {
                    "防遗忘已关闭：将保持静默等待"
                }
                Text(
                    text = antiForgetText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = extras.onWaitingContainer.copy(alpha = 0.75f)
                )
            } else {
                val ringTrack = extras.mutedTrack
                val ringColor = when (status) {
                    RunStatus.COMPLETED -> extras.successAccent
                    RunStatus.PAUSED_MANUAL -> extras.waitingAccent
                    else -> MaterialTheme.colorScheme.primary
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(188.dp)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokeWidth = 10.dp.toPx()
                        drawArc(
                            color = ringTrack,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                        )
                        val sweep = if (status == RunStatus.COMPLETED) 360f else (360f * progress)
                        drawArc(
                            color = ringColor,
                            startAngle = -90f,
                            sweepAngle = sweep,
                            useCenter = false,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                        )
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        val displayText = when (status) {
                            RunStatus.COMPLETED -> "已完成"
                            RunStatus.RINGING -> "到点"
                            else -> DurationFormatter.formatCountdown(remainingMs)
                        }
                        Text(
                            text = displayText,
                            style = MaterialTheme.typography.displayLarge.copy(
                                fontSize = if (displayText.length >= 7) 40.sp else 48.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val stepSub = when (status) {
                            RunStatus.COMPLETED -> "随时可再来一轮"
                            else -> {
                                val label = currentStep?.label?.takeIf { it.isNotBlank() } ?: "第 ${currentIndex + 1} 段"
                                val dur = DurationFormatter.formatMinutes(currentStep?.durationMinutes ?: 30)
                                "$label · $dur"
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stepSub,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PrimaryActionSection(
    status: RunStatus,
    nextStep: IntervalStep?,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onSkip: () -> Unit,
    onAcknowledge: () -> Unit,
    onContinueNext: () -> Unit,
    onCancelRun: () -> Unit
) {
    val extras = LocalSeqAlarmExtras.current

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        when (status) {
            RunStatus.IDLE -> {
                Button(
                    onClick = onStart,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("开始本轮提醒", style = MaterialTheme.typography.labelLarge)
                }
            }

            RunStatus.RUNNING -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onPause,
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Icon(Icons.Rounded.Pause, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("暂停", style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(
                        onClick = onSkip,
                        modifier = Modifier.height(54.dp),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("提前结束本段")
                    }
                    OutlinedButton(
                        onClick = onCancelRun,
                        modifier = Modifier.height(54.dp),
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = "取消本轮")
                    }
                }
            }

            RunStatus.PAUSED_MANUAL -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onResume,
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("恢复计时", style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(
                        onClick = onCancelRun,
                        modifier = Modifier.height(54.dp),
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Text("取消本轮")
                    }
                }
            }

            RunStatus.RINGING -> {
                Button(
                    onClick = onAcknowledge,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp),
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = extras.waitingAccent,
                        contentColor = extras.onWaitingAccent
                    )
                ) {
                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("知道了（停止响铃并暂停）", style = MaterialTheme.typography.labelLarge)
                }
            }

            RunStatus.WAITING_CONTINUE -> {
                val nextText = nextStep?.let { DurationFormatter.formatMinutes(it.durationMinutes) } ?: "下一段"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onContinueNext,
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp),
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = extras.waitingAccent,
                            contentColor = extras.onWaitingAccent
                        )
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("继续下一段（$nextText）", style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(
                        onClick = onCancelRun,
                        modifier = Modifier.height(56.dp),
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Text("取消")
                    }
                }
            }

            RunStatus.COMPLETED -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onStart,
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("再来一轮", style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(
                        onClick = onCancelRun,
                        modifier = Modifier.height(54.dp),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text("复位")
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelineStepRow(
    index: Int,
    total: Int,
    step: IntervalStep,
    isCompleted: Boolean,
    completedAtMs: Long?,
    isCurrent: Boolean,
    isWaitingNext: Boolean,
    status: RunStatus,
    borderColor: androidx.compose.ui.graphics.Color,
    waitingAccent: androidx.compose.ui.graphics.Color,
    successAccent: androidx.compose.ui.graphics.Color
) {
    val bgColor = when {
        isCurrent -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        isWaitingNext -> waitingAccent.copy(alpha = 0.12f)
        else -> MaterialTheme.colorScheme.surface
    }

    val strokeColor = when {
        isCurrent -> MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
        isWaitingNext -> waitingAccent.copy(alpha = 0.6f)
        else -> borderColor
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = bgColor,
        border = BorderStroke(1.dp, strokeColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val dotBg = when {
                isCompleted -> successAccent
                isCurrent -> MaterialTheme.colorScheme.primary
                isWaitingNext -> waitingAccent
                else -> MaterialTheme.colorScheme.surfaceVariant
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(dotBg)
            ) {
                if (isCompleted) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = androidx.compose.ui.graphics.Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                } else {
                    Text(
                        text = "${index + 1}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isCurrent || isWaitingNext) {
                            androidx.compose.ui.graphics.Color.White
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                val titleText = step.label.ifBlank { "第 ${index + 1}/$total 段" }
                Text(
                    text = titleText,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isCompleted) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
                val subText = when {
                    isCompleted && completedAtMs != null -> "已完成 · ${DurationFormatter.formatClockTime(completedAtMs)}"
                    isCurrent && status == RunStatus.RUNNING -> "正在计时中"
                    isCurrent && status == RunStatus.PAUSED_MANUAL -> "已手动暂停"
                    isCurrent && status == RunStatus.WAITING_CONTINUE -> "刚完成，已暂停"
                    isWaitingNext -> "下一段 · 点「继续」后开始"
                    else -> "待执行"
                }
                Text(
                    text = subText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isWaitingNext) waitingAccent else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
            ) {
                Text(
                    text = DurationFormatter.formatMinutes(step.durationMinutes),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}
