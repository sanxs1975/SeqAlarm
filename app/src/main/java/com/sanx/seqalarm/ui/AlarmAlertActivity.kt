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
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sanx.seqalarm.SeqAlarmApp
import com.sanx.seqalarm.alarm.AlarmRingingService
import com.sanx.seqalarm.alarm.AlarmScheduler
import com.sanx.seqalarm.alarm.NotificationChannels
import com.sanx.seqalarm.domain.DurationFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AlarmAlertActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val planName = intent.getStringExtra(AlarmScheduler.EXTRA_PLAN_NAME).orEmpty().ifBlank { "时序闹钟" }
        val stepIndex = intent.getIntExtra(AlarmScheduler.EXTRA_STEP_INDEX, 0)
        val totalSteps = intent.getIntExtra(AlarmScheduler.EXTRA_TOTAL_STEPS, 1)
        val stepMinutes = intent.getIntExtra(AlarmScheduler.EXTRA_STEP_DURATION_MINUTES, 30)
        val stepLabel = intent.getStringExtra(AlarmScheduler.EXTRA_STEP_LABEL).orEmpty()
        val nextPreview = intent.getStringExtra(AlarmScheduler.EXTRA_NEXT_PREVIEW).orEmpty()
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
                    isTest = isTest,
                    onAcknowledge = { handleAcknowledge(isTest) }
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
}

@Composable
private fun AlarmAlertScreen(
    planName: String,
    stepIndex: Int,
    totalSteps: Int,
    stepMinutes: Int,
    stepLabel: String,
    nextPreview: String,
    isTest: Boolean,
    onAcknowledge: () -> Unit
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

    val durationText = DurationFormatter.formatMinutes(stepMinutes)
    val stepTitle = if (stepLabel.isNotBlank()) {
        "第 ${stepIndex + 1}/$totalSteps 段 · $stepLabel"
    } else {
        "第 ${stepIndex + 1}/$totalSteps 段"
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
            .padding(horizontal = 24.dp, vertical = 32.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                color = Color.White.copy(alpha = 0.1f),
                shape = RoundedCornerShape(999.dp)
            ) {
                Text(
                    text = if (isTest) "锁屏强提醒试响" else planName,
                    color = Color(0xFFE5E7EB),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(180.dp)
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
                            .size(92.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFF59E0B))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = Color(0xFF1F1300),
                            modifier = Modifier.size(44.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(28.dp))

                Text(
                    text = stepTitle,
                    color = Color(0xFFFBBF24),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "$durationText 已到点",
                    color = Color.White,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(16.dp))

                val hint = when {
                    isTest -> "点击下方按钮即可停止响铃与震动"
                    nextPreview.isNotBlank() -> "点击「知道了」后暂停计时\n下一段：$nextPreview"
                    else -> "这是本轮最后一段，点击「知道了」完成本轮"
                }

                Text(
                    text = hint,
                    color = Color(0xFFD1D5DB),
                    fontSize = 15.sp,
                    lineHeight = 23.sp,
                    textAlign = TextAlign.Center
                )
            }

            Button(
                onClick = onAcknowledge,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp),
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFF59E0B),
                    contentColor = Color(0xFF1F1300)
                )
            ) {
                Text(
                    text = "知道了",
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
