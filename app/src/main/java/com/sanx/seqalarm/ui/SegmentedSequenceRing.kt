package com.sanx.seqalarm.ui

import android.provider.Settings
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sanx.seqalarm.model.IntervalStep
import com.sanx.seqalarm.model.RunStatus
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal data class SegmentArcSpec(
    val startAngle: Float,
    val sweepAngle: Float
)

/**
 * Computes per-segment start/sweep angles over 360 degrees.
 * - Single segment: full 360 degrees with 0 gap.
 * - Multiple segments: reserves gap degrees and guarantees >= minSweep per segment
 *   so short segments are never swallowed by rounded stroke caps.
 */
internal fun computeSegmentArcSpecs(
    durationsMinutes: List<Int>,
    gapDegrees: Float = 4f,
    minSweepDegrees: Float = 12f
): List<SegmentArcSpec> {
    if (durationsMinutes.isEmpty()) return emptyList()
    if (durationsMinutes.size == 1) {
        return listOf(SegmentArcSpec(startAngle = -90f, sweepAngle = 360f))
    }

    val n = durationsMinutes.size
    val effectiveGap = gapDegrees.coerceAtMost(360f / (n * 3f))
    val totalAvailable = (360f - n * effectiveGap).coerceAtLeast(n * 2f)
    val effectiveMin = minSweepDegrees.coerceAtMost(totalAvailable / n)
    val distributable = (totalAvailable - n * effectiveMin).coerceAtLeast(0f)

    val safeDurations = durationsMinutes.map { it.coerceAtLeast(1).toFloat() }
    val totalDuration = safeDurations.sum().coerceAtLeast(1f)

    val result = ArrayList<SegmentArcSpec>(n)
    var cursor = -90f + effectiveGap / 2f
    for (dur in safeDurations) {
        val sweep = effectiveMin + distributable * (dur / totalDuration)
        result.add(SegmentArcSpec(startAngle = cursor, sweepAngle = sweep))
        cursor += sweep + effectiveGap
    }
    return result
}

@Composable
fun SegmentedSequenceRing(
    steps: List<IntervalStep>,
    currentIndex: Int,
    status: RunStatus,
    currentSegmentElapsedFraction: Float,
    primaryColor: Color,
    trackColor: Color,
    waitingColor: Color,
    successColor: Color,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isStarted by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            isStarted = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val reduceMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)
    }

    val shouldAnimate = isStarted && !reduceMotion &&
        (status == RunStatus.RUNNING || status == RunStatus.WAITING_CONTINUE)

    val dotAlpha: Float
    val waitingPulseAlpha: Float
    if (shouldAnimate) {
        val transition = rememberInfiniteTransition(label = "segRingPulse")
        val animatedDot by transition.animateFloat(
            initialValue = 0.45f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(1100),
                repeatMode = RepeatMode.Reverse
            ),
            label = "dotAlpha"
        )
        val animatedWaiting by transition.animateFloat(
            initialValue = 0.42f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(1500),
                repeatMode = RepeatMode.Reverse
            ),
            label = "waitingAlpha"
        )
        dotAlpha = animatedDot
        waitingPulseAlpha = animatedWaiting
    } else {
        dotAlpha = 1.0f
        waitingPulseAlpha = 1.0f
    }

    val arcSpecs = remember(steps) {
        computeSegmentArcSpecs(steps.map { it.durationMinutes })
    }

    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val strokePx = 10.dp.toPx()
        val outerStrokePx = 15.dp.toPx()
        val radius = (size.minDimension / 2f - outerStrokePx).coerceAtLeast(10f)
        val topLeft = Offset(cx - radius, cy - radius)
        val arcSize = Size(radius * 2f, radius * 2f)

        val elapsed = currentSegmentElapsedFraction.coerceIn(0f, 1f)

        arcSpecs.forEachIndexed { index, spec ->
            when {
                status == RunStatus.COMPLETED || index < currentIndex -> {
                    val color = if (status == RunStatus.COMPLETED) successColor else primaryColor
                    drawArc(
                        color = color,
                        startAngle = spec.startAngle,
                        sweepAngle = spec.sweepAngle,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                }

                index == currentIndex && status == RunStatus.WAITING_CONTINUE -> {
                    // Base highlight + breathing amber arc for human gate wait
                    drawArc(
                        color = waitingColor.copy(alpha = 0.25f),
                        startAngle = spec.startAngle,
                        sweepAngle = spec.sweepAngle,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = outerStrokePx, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = waitingColor.copy(alpha = waitingPulseAlpha),
                        startAngle = spec.startAngle,
                        sweepAngle = spec.sweepAngle,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                }

                index == currentIndex && (status == RunStatus.RUNNING || status == RunStatus.PAUSED_MANUAL || status == RunStatus.RINGING) -> {
                    // Track background
                    drawArc(
                        color = trackColor.copy(alpha = 0.7f),
                        startAngle = spec.startAngle,
                        sweepAngle = spec.sweepAngle,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )

                    val activeColor = when (status) {
                        RunStatus.PAUSED_MANUAL -> waitingColor
                        RunStatus.RINGING -> waitingColor
                        else -> primaryColor
                    }
                    val activeSweep = when (status) {
                        RunStatus.RINGING -> spec.sweepAngle
                        else -> (spec.sweepAngle * elapsed).coerceAtLeast(0f)
                    }
                    if (activeSweep > 0.5f) {
                        drawArc(
                            color = activeColor,
                            startAngle = spec.startAngle,
                            sweepAngle = activeSweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                        if (status == RunStatus.RUNNING) {
                            val tipAngleRad = (spec.startAngle + activeSweep) * (PI / 180.0)
                            val tipCenter = Offset(
                                (cx + radius * cos(tipAngleRad)).toFloat(),
                                (cy + radius * sin(tipAngleRad)).toFloat()
                            )
                            drawCircle(
                                color = activeColor.copy(alpha = dotAlpha * 0.35f),
                                radius = 9.dp.toPx(),
                                center = tipCenter
                            )
                            drawCircle(
                                color = activeColor.copy(alpha = dotAlpha),
                                radius = 6.dp.toPx(),
                                center = tipCenter
                            )
                            drawCircle(
                                color = Color.White.copy(alpha = dotAlpha),
                                radius = 2.5.dp.toPx(),
                                center = tipCenter
                            )
                        }
                    }
                }

                else -> {
                    // Upcoming / IDLE segment
                    drawArc(
                        color = trackColor.copy(alpha = 0.65f),
                        startAngle = spec.startAngle,
                        sweepAngle = spec.sweepAngle,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                }
            }
        }
    }
}
