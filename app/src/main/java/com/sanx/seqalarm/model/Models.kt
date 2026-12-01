package com.sanx.seqalarm.model

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
enum class DismissMode(val displayName: String, val subtitle: String) {
    ONE_TAP("一键确认", "点击「知道了」立即停铃"),
    SLIDE_TO_DISMISS("滑动防误触", "向右滑动滑块确认完成"),
    CHECKLIST_FIRST("先勾行动备注", "勾选本段行动备注后解锁确认")
}

@Serializable
data class IntervalStep(
    val id: String = UUID.randomUUID().toString(),
    val durationMinutes: Int,
    val label: String = "",
    val actionNote: String = ""
)

@Serializable
data class ReminderPlan(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val steps: List<IntervalStep>,
    val updatedAtMs: Long = System.currentTimeMillis(),
    val category: String = "CUSTOM",
    val dismissMode: DismissMode = DismissMode.ONE_TAP,
    val antiForgetIntervalMinutesOverride: Int? = null
) {
    val totalMinutes: Int
        get() = steps.sumOf { it.durationMinutes }
}

@Serializable
enum class RunStatus {
    IDLE,
    RUNNING,
    PAUSED_MANUAL,
    RINGING,
    WAITING_CONTINUE,
    COMPLETED
}

@Serializable
data class ActiveRunState(
    val planId: String = "",
    val status: RunStatus = RunStatus.IDLE,
    val currentStepIndex: Int = 0,
    val stepEndTimeMs: Long = 0L,
    val remainingMsWhenPaused: Long = 0L,
    val completedStepTimesMs: Map<Int, Long> = emptyMap(),
    val waitingSinceMs: Long = 0L,
    val antiForgetCount: Int = 0,
    val ringStartedMs: Long = 0L,
    val nextAntiForgetAtMs: Long = 0L
)

@Serializable
enum class AppThemeStyle(val displayName: String, val subtitle: String) {
    INDIGO("冷静现代", "纯白 / 纯黑 · 靛蓝"),
    AMBER("温暖活力", "暖米 / 炭黑 · 琥珀橙"),
    EMERALD("极简护眼", "柔灰 / 深青 · 翡翠绿")
}

@Serializable
enum class AppearanceMode(val displayName: String) {
    SYSTEM("跟随系统"),
    LIGHT("浅色"),
    DARK("深色")
}

@Serializable
data class AppSettings(
    val themeStyle: AppThemeStyle = AppThemeStyle.INDIGO,
    val appearanceMode: AppearanceMode = AppearanceMode.SYSTEM,
    val ringtoneUri: String? = null,
    val volumePercent: Int = 90,
    val rampUpVolume: Boolean = true,
    val vibrateEnabled: Boolean = true,
    val antiForgetEnabled: Boolean = true,
    val antiForgetIntervalMinutes: Int = 15,
    val maxAntiForgetCount: Int = 5,
    val maxRingingMinutes: Int = 3
)
