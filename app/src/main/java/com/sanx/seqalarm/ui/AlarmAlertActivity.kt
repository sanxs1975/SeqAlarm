package com.sanx.seqalarm.ui

import android.app.NotificationManager
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sanx.seqalarm.SeqAlarmApp
import com.sanx.seqalarm.alarm.AlarmRingingService
import com.sanx.seqalarm.alarm.AlarmScheduler
import com.sanx.seqalarm.alarm.NotificationChannels
import com.sanx.seqalarm.domain.DurationFormatter
import com.sanx.seqalarm.model.DismissMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class AlarmAlertActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Keep lock-screen direct interaction without triggering keyguard password prompt
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val planName = intent.getStringExtra(AlarmScheduler.EXTRA_PLAN_NAME).orEmpty().ifBlank { "时序闹钟" }
        val stepIndex = intent.getIntExtra(AlarmScheduler.EXTRA_STEP_INDEX, 0)
        val totalSteps = intent.getIntExtra(AlarmScheduler.EXTRA_TOTAL_STEPS, 1)
        val stepMinutes = intent.getIntExtra(AlarmScheduler.EXTRA_STEP_DURATION_MINUTES, 30)
        val stepLabel = intent.getStringExtra(AlarmScheduler.EXTRA_STEP_LABEL).orEmpty()
        val nextPreview = intent.getStringExtra(AlarmScheduler.EXTRA_NEXT_PREVIEW).orEmpty()
        val actionNote = intent.getStringExtra(AlarmScheduler.EXTRA_ACTION_NOTE).orEmpty()
        val nextActionNote = intent.getStringExtra(AlarmScheduler.EXTRA_NEXT_ACTION_NOTE).orEmpty()
        val dismissModeName = intent.getStringExtra(AlarmScheduler.EXTRA_DISMISS_MODE).orEmpty()
        val dismissMode = runCatching { DismissMode.valueOf(dismissModeName) }.getOrDefault(DismissMode.ONE_TAP)
        val ringStartedMs = intent.getLongExtra(AlarmScheduler.EXTRA_RING_STARTED_MS, 0L)
            .takeIf { it > 0L } ?: System.currentTimeMillis()
        val isTest = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_TEST, false)

        setContent {
            MaterialTheme {
                AlarmAlertScreen(
                    planName = planName,
                    stepIndex = stepIndex,
                    totalSteps = totalSteps,
                    stepMinutes = stepMinutes,
                    stepLabel = stepLabel,
                    nextPreview = nextPreview,
                    actionNote = actionNote,
                    nextActionNote = nextActionNote,
                    dismissMode = dismissMode,
                    ringStartedMs = ringStartedMs,
                    isTest = isTest,
                    onAcknowledge = { handleAcknowledge(isTest) },
                    onSnooze5m = { handleSnooze5m() }
                )
            }
        }
    }

    private fun handleAcknowledge(isTest: Boolean) {
        val app = application as SeqAlarmApp
        if (isTest) {
            val stopIntent = Intent(this, AlarmRingingService::class.java).apply {
                action = AlarmRingingService.ACTION_STOP
            }
            runCatching { startService(stopIntent) }
            getSystemService(NotificationManager::class.java)
                ?.cancel(NotificationChannels.NOTIF_ID_ALARM)
            finish()
        } else {
            CoroutineScope(Dispatchers.IO).launch {
                app.timerController.acknowledgeAlarm()
            }
            val mainIntent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            startActivity(mainIntent)
            finish()
        }
    }

    private fun handleSnooze5m() {
        val app = application as SeqAlarmApp
        CoroutineScope(Dispatchers.IO).launch {
            app.timerController.snoozeRinging(5 * 60_000L)
        }
        finish()
    }
}

@Composable
private fun AlarmAlertScreen(
    planName: String,
    stepIndex: Int,
    totalSteps: Int,
    stepMinutes: Int,
    stepLabel: String,
    nextPreview: String,
    actionNote: String,
    nextActionNote: String,
    dismissMode: DismissMode,
    ringStartedMs: Long,
    isTest: Boolean,
    onAcknowledge: () -> Unit,
    onSnooze5m: () -> Unit
) {
    val transition = rememberInfiniteTransition(label = "pulse")
    val pulse by transition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(ringStartedMs) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1000L)
        }
    }
    val ringingElapsedSec = ((nowMs - ringStartedMs).coerceAtLeast(0L) / 1000L).toInt()
    val ringingText = String.format("%02d:%02d", ringingElapsedSec / 60, ringingElapsedSec % 60)

    var checklistChecked by remember { mutableStateOf(false) }

    val durationText = DurationFormatter.formatMinutes(stepMinutes)
    val stepTitle = if (stepLabel.isNotBlank()) {
        "第 ${stepIndex + 1}/$totalSteps 阶段完成 · $stepLabel"
    } else {
        "第 ${stepIndex + 1}/$totalSteps 阶段完成"
    }

    val effectiveNote = actionNote.ifBlank {
        if (stepLabel.isNotBlank()) "完成「$stepLabel」阶段并确认" else "确认已完成本阶段事项"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0A0D16),
                        Color(0xFF141B2D),
                        Color(0xFF0A0D16)
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 24.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 1. Top status badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = Color.White.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = if (isTest) "锁屏强提醒试响 · 已响铃 $ringingText" else "$planName · 已响铃 $ringingText",
                        color = Color(0xFFE5E7EB),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // 2. Center pulse + Core Action Card + Next Preview Card
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(136.dp)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawCircle(
                            color = Color(0xFFF59E0B).copy(alpha = 0.14f),
                            radius = (size.minDimension / 2f) * pulse
                        )
                        drawCircle(
                            color = Color(0xFFF59E0B).copy(alpha = 0.24f),
                            radius = (size.minDimension / 2.8f) * (0.95f + (pulse - 0.85f) * 0.4f)
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(74.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFF59E0B))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = Color(0xFF1F1300),
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = stepTitle,
                    color = Color(0xFFFBBF24),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "$durationText 已到点",
                    color = Color.White,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Core action card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = Color.White.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.35f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .let { mod ->
                                if (dismissMode == DismissMode.CHECKLIST_FIRST) {
                                    mod.clickable { checklistChecked = !checklistChecked }
                                } else {
                                    mod
                                }
                            }
                            .padding(horizontal = 18.dp, vertical = 14.dp)
                    ) {
                        Text(
                            text = if (dismissMode == DismissMode.CHECKLIST_FIRST) "本段行动确认（请先勾选）" else "本段行动提示",
                            color = Color(0xFFFBBF24),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (dismissMode == DismissMode.CHECKLIST_FIRST) {
                                Checkbox(
                                    checked = checklistChecked,
                                    onCheckedChange = { checklistChecked = it },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = Color(0xFFF59E0B),
                                        uncheckedColor = Color(0xFFD1D5DB),
                                        checkmarkColor = Color(0xFF1F1300)
                                    )
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(
                                text = effectiveNote,
                                color = Color.White,
                                fontSize = 17.sp,
                                lineHeight = 24.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                if (nextPreview.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White.copy(alpha = 0.05f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = "下一段：$nextPreview",
                                color = Color(0xFFE5E7EB),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (nextActionNote.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = nextActionNote,
                                    color = Color(0xFF9CA3AF),
                                    fontSize = 13.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                } else if (!isTest) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "这是本轮最后一段，确认后即完成本轮",
                        color = Color(0xFF9CA3AF),
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // 3. Bottom interaction area
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                when (dismissMode) {
                    DismissMode.SLIDE_TO_DISMISS -> {
                        SlideToUnlockBar(
                            label = "向右滑动确认完成",
                            onUnlocked = onAcknowledge
                        )
                    }
                    DismissMode.ONE_TAP, DismissMode.CHECKLIST_FIRST -> {
                        val enabled = dismissMode != DismissMode.CHECKLIST_FIRST || checklistChecked
                        Button(
                            onClick = onAcknowledge,
                            enabled = enabled,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp),
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFF59E0B),
                                contentColor = Color(0xFF1F1300),
                                disabledContainerColor = Color(0xFFF59E0B).copy(alpha = 0.25f),
                                disabledContentColor = Color.White.copy(alpha = 0.5f)
                            )
                        ) {
                            Text(
                                text = if (enabled) "知道了" else "请先勾选上方行动备注",
                                fontSize = if (enabled) 20.sp else 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                if (!isTest) {
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(onClick = onSnooze5m) {
                        Text(
                            text = "延后 5 分钟响铃",
                            color = Color(0xFFD1D5DB),
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SlideToUnlockBar(
    label: String,
    onUnlocked: () -> Unit
) {
    val thumbSize = 56.dp
    val trackHeight = 64.dp
    var triggered by remember { mutableStateOf(false) }
    var rawOffsetPx by remember { mutableFloatStateOf(0f) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(trackHeight)
            .clip(RoundedCornerShape(999.dp))
            .background(Color.White.copy(alpha = 0.12f))
            .padding(4.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        val density = LocalDensity.current
        val maxOffsetPx = with(density) { (maxWidth - thumbSize).toPx().coerceAtLeast(1f) }
        val animatedOffset by animateFloatAsState(
            targetValue = rawOffsetPx,
            animationSpec = tween(durationMillis = 150),
            label = "slideThumb"
        )
        val progress = (animatedOffset / maxOffsetPx).coerceIn(0f, 1f)

        Text(
            text = label,
            color = Color(0xFFE5E7EB),
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .align(Alignment.Center)
                .alpha((1f - progress * 1.4f).coerceIn(0f, 1f))
        )

        Box(
            modifier = Modifier
                .offset { IntOffset(animatedOffset.roundToInt(), 0) }
                .size(thumbSize)
                .clip(CircleShape)
                .background(Color(0xFFF59E0B))
                .pointerInput(maxOffsetPx) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (!triggered) {
                                if (rawOffsetPx >= maxOffsetPx * 0.85f) {
                                    triggered = true
                                    rawOffsetPx = maxOffsetPx
                                    onUnlocked()
                                } else {
                                    rawOffsetPx = 0f
                                }
                            }
                        },
                        onDragCancel = {
                            if (!triggered) rawOffsetPx = 0f
                        },
                        onHorizontalDrag = { _, dragAmount ->
                            if (!triggered) {
                                rawOffsetPx = (rawOffsetPx + dragAmount).coerceIn(0f, maxOffsetPx)
                                if (rawOffsetPx >= maxOffsetPx * 0.92f) {
                                    triggered = true
                                    rawOffsetPx = maxOffsetPx
                                    onUnlocked()
                                }
                            }
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = label,
                tint = Color(0xFF1F1300),
                modifier = Modifier.size(30.dp)
            )
        }
    }
}
