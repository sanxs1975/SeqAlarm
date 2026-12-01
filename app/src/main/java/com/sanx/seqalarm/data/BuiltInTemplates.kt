package com.sanx.seqalarm.data

import com.sanx.seqalarm.model.DismissMode
import com.sanx.seqalarm.model.IntervalStep
import com.sanx.seqalarm.model.ReminderPlan
import java.util.UUID

object BuiltInTemplates {

    val all: List<ReminderPlan> = listOf(
        ReminderPlan(
            id = "tpl-exam-sprint",
            name = "深度备考冲刺",
            category = "EXAM_SPRINT",
            dismissMode = DismissMode.SLIDE_TO_DISMISS,
            antiForgetIntervalMinutesOverride = 5,
            steps = listOf(
                IntervalStep(
                    id = "tpl-exam-1",
                    durationMinutes = 45,
                    label = "专注刷题",
                    actionNote = "关闭消息通知，完成一套真题训练"
                ),
                IntervalStep(
                    id = "tpl-exam-2",
                    durationMinutes = 10,
                    label = "离座休整",
                    actionNote = "起身喝水、远眺放松，切勿刷短视频"
                ),
                IntervalStep(
                    id = "tpl-exam-3",
                    durationMinutes = 45,
                    label = "错题复盘",
                    actionNote = "整理本轮错题并归纳考点"
                ),
                IntervalStep(
                    id = "tpl-exam-4",
                    durationMinutes = 15,
                    label = "阶段总结",
                    actionNote = "记录今日掌握进度，收尾整理"
                )
            )
        ),
        ReminderPlan(
            id = "tpl-cooking-flow",
            name = "精细烹饪/烘焙",
            category = "COOKING_FLOW",
            dismissMode = DismissMode.CHECKLIST_FIRST,
            antiForgetIntervalMinutesOverride = 3,
            steps = listOf(
                IntervalStep(
                    id = "tpl-cook-1",
                    durationMinutes = 15,
                    label = "备菜腌制",
                    actionNote = "确认调料腌制入味，预热锅具/烤箱"
                ),
                IntervalStep(
                    id = "tpl-cook-2",
                    durationMinutes = 40,
                    label = "主火炖煮/一发",
                    actionNote = "检查汤汁余量或面团发酵状态"
                ),
                IntervalStep(
                    id = "tpl-cook-3",
                    durationMinutes = 15,
                    label = "翻面加辅料",
                    actionNote = "加入配菜/翻面，调整火力"
                ),
                IntervalStep(
                    id = "tpl-cook-4",
                    durationMinutes = 10,
                    label = "收汁出锅",
                    actionNote = "关火装盘，注意防烫"
                )
            )
        ),
        ReminderPlan(
            id = "tpl-medical-care",
            name = "用药与理疗护理",
            category = "MEDICAL_CARE",
            dismissMode = DismissMode.CHECKLIST_FIRST,
            antiForgetIntervalMinutesOverride = 10,
            steps = listOf(
                IntervalStep(
                    id = "tpl-med-1",
                    durationMinutes = 30,
                    label = "餐后首剂用药",
                    actionNote = "温水送服指定药物并记录时间"
                ),
                IntervalStep(
                    id = "tpl-med-2",
                    durationMinutes = 120,
                    label = "局部护理/观察",
                    actionNote = "检查体温或患处情况，进行二次外敷"
                ),
                IntervalStep(
                    id = "tpl-med-3",
                    durationMinutes = 240,
                    label = "睡前巩固剂量",
                    actionNote = "完成晚间用药并准备休息"
                )
            )
        ),
        ReminderPlan(
            id = "tpl-workout-interval",
            name = "力量与康复训练",
            category = "WORKOUT_INTERVAL",
            dismissMode = DismissMode.ONE_TAP,
            antiForgetIntervalMinutesOverride = 3,
            steps = listOf(
                IntervalStep(
                    id = "tpl-work-1",
                    durationMinutes = 10,
                    label = "动态热身",
                    actionNote = "关节活动与核心激活"
                ),
                IntervalStep(
                    id = "tpl-work-2",
                    durationMinutes = 15,
                    label = "主项训练组",
                    actionNote = "完成 4 组目标动作，记录负重"
                ),
                IntervalStep(
                    id = "tpl-work-3",
                    durationMinutes = 3,
                    label = "心率平复",
                    actionNote = "小口补水，调整呼吸"
                ),
                IntervalStep(
                    id = "tpl-work-4",
                    durationMinutes = 10,
                    label = "静态拉伸",
                    actionNote = "放松目标肌群，避免次日酸痛"
                )
            )
        )
    )

    fun createUserCopy(template: ReminderPlan): ReminderPlan = template.copy(
        id = UUID.randomUUID().toString(),
        steps = template.steps.map { step ->
            step.copy(id = UUID.randomUUID().toString())
        },
        updatedAtMs = System.currentTimeMillis()
    )
}
