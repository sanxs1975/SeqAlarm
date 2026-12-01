# SeqAlarm 演进开发规格说明书 (`SPEC.md`)

> **文档定位**：本规格说明书用于指导 **SeqAlarm**（包名 `com.sanx.seqalarm`）从 V1.0 向 V1.1–V1.3 演进，严格遵循 **“零后台常驻进程 + 系统原生强唤醒 + 后台 0 MB 常驻内存”** 架构原则，同时保持对 V1.0 DataStore 持久化数据的向后兼容。

---

## 0. 全局架构约束与技术栈基线

* **目标平台**：Android 12 – Android 15+ (`minSdk = 31`, `targetSdk = 35`)
* **语言与 UI**：Kotlin 2.1+, Jetpack Compose (Material 3), Jetpack Glance (`androidx.glance:glance-appwidget:1.1.1`)
* **持久化存储**：Jetpack DataStore Preferences + `kotlinx.serialization` JSON（开启 `ignoreUnknownKeys = true` 与 `encodeDefaults = true`，确保版本升级平滑反序列化）
* **并发与生命周期**：Kotlin Coroutines + StateFlow + `Mutex` 串行状态变更（严禁使用后台保活 `WorkManager` 轮询）
* **内存目标**：后台运行态 **0 MB 常驻内存**（无后台常驻 Service），仅在 `RINGING` 响铃期短暂拉起 `AlarmRingingService`（`foregroundServiceType="mediaPlayback"`）并在确认后立即 `stopSelf()`。
* **绝对红线**：
  1. 任何情况下不得使用 `Handler.postDelayed` 或 `Timer` 在后台进程中维护倒计时。
  2. 所有时间计算必须基于墙钟绝对时间戳（`System.currentTimeMillis()`）持久化存储，支持进程被杀、系统重启、手动修改系统时间后的幂等自愈。
  3. 所有 `BroadcastReceiver.onReceive()` 中的异步 DataStore / 状态机操作必须使用 `goAsync()` 持有 `PendingResult` 并在 `finally` 中 `finish()`，防止冷启动唤醒时进程提前被回收。

---

## 1. V1.1 规格：有限状态机（FSM）加固与防丢闹钟架构

### 1.1 核心领域模型 (`com.sanx.seqalarm.model`)

保留 V1.0 已有字段与枚举名称并向后兼容扩展（所有新增字段提供默认值）：

* **`RunStatus`**：`IDLE`、`RUNNING`、`PAUSED_MANUAL`（V1.0 已有手动暂停态）、`RINGING`、`WAITING_CONTINUE`（暂停等待确认，防遗忘闹钟已激活）、`COMPLETED`。
* **`DismissMode`**：
  * `ONE_TAP`：默认，一键点击“知道了”。
  * `SLIDE_TO_DISMISS`：防误触，向右滑动滑块确认。
  * `CHECKLIST_FIRST`：防敷衍，需先勾选当前阶段行动备注，再解锁确认按钮。
* **`IntervalStep`**：在 `id`、`durationMinutes`、`label` 基础上新增 `actionNote: String = ""`（阶段结束时提醒用户执行的具体动作）；不新增冗余 `index` 字段，始终以列表下标为准。
* **`ReminderPlan`**：在 `id`、`name`、`steps`、`updatedAtMs` 基础上新增 `category: String = "CUSTOM"`、`dismissMode: DismissMode = DismissMode.ONE_TAP`、`antiForgetIntervalMinutesOverride: Int? = null`。
* **`ActiveRunState`**：在 `planId`、`status`、`currentStepIndex`、`stepEndTimeMs`、`remainingMsWhenPaused`、`completedStepTimesMs`、`waitingSinceMs`、`antiForgetCount` 基础上新增 `ringStartedMs: Long = 0L`、`nextAntiForgetAtMs: Long = 0L`。
* **`AppSettings`**：在已有主题、铃声、音量、震动与防遗忘配置基础上新增 `maxAntiForgetCount: Int = 5`（防遗忘提醒最大次数上限）与 `maxRingingMinutes: Int = 3`（单次响铃超时自动静音兜底时长）。

### 1.2 状态机流转规则 (`RunStateMachine` + `TimerController`)

所有状态变更由 `TimerController` 内部通过 `Mutex` 串行加锁执行，确保 **“DataStore 落盘 → `AlarmManager` 调度 → 通知/Glance 小组件刷新”** 原子化完成：

1. **`startPlan(planId)`**：前置 `IDLE` / `COMPLETED`（或覆盖当前非活动态），设置 `status = RUNNING`、`currentStepIndex = 0`、`stepEndTimeMs = now + firstDurationMs`，调度主闹钟并刷新小组件。
2. **`onAlarmTriggered(isTest)`**（由 `AlarmReceiver` 触发）：前置 `RUNNING` / `PAUSED_MANUAL`，变更 `status = RINGING`、`ringStartedMs = now`，启动 `AlarmRingingService`（`foregroundServiceType="mediaPlayback"`）。
3. **`acknowledgeAlarm()`**（用户在响铃页或通知栏确认“知道了”）：
   * 停止 `AlarmRingingService` 与响铃通知。
   * 分支 A（`currentSegmentIndex < plan.steps.lastIndex`）：`status = WAITING_CONTINUE`、`waitingSinceMs = now`、`antiForgetCount = 0`、`ringStartedMs = 0L`；计算下一次防遗忘时间 `nextAntiForgetAtMs` 并调度防遗忘闹钟；发送“等待继续”常驻状态通知；刷新小组件。
   * 分支 B（最后一段）：`status = COMPLETED`；取消所有闹钟与状态通知；刷新小组件。（注：本地历史复盘记录模型与 UI 延后至 V1.4 版本，本版不引入额外表结构。）
4. **`continueNextStep()`**：前置 `WAITING_CONTINUE`，取消防遗忘闹钟与通知，推进 `currentStepIndex + 1`，进入 `RUNNING` 并调度下一段主闹钟；刷新小组件。
5. **`extendCurrentStep(deltaMs)`**（运行中/手动暂停时顺延，如 `+5 分钟`）：
   * `RUNNING` 态：取 `maxOf(stepEndTimeMs, now) + deltaMs` 更新 `stepEndTimeMs`，覆盖调度主闹钟并刷新小组件。
   * `PAUSED_MANUAL` 态：更新 `remainingMsWhenPaused` 并刷新小组件。
6. **`snoozeRinging(deltaMs)`**（响铃中点击“延后 5 分钟响铃”）：
   * 前置 `RINGING`，停止 `AlarmRingingService` 与响铃通知，流转回 `RUNNING`、`stepEndTimeMs = now + deltaMs`、`ringStartedMs = 0L`，重新调度主闹钟并刷新小组件。
7. **`onAntiForgetTriggered()`**（由 `AntiForgetReceiver` 触发）：
   * 前置 `WAITING_CONTINUE` 且防遗忘开启。
   * 若 `antiForgetCount >= settings.maxAntiForgetCount`：发送「已达防遗忘提醒上限」最终提醒通知，停止继续续约防遗忘闹钟，避免无人值守时无限唤醒耗电。
   * 否则递增 `antiForgetCount`，发送高优先级防遗忘通知（含“继续下一段”“取消本轮”快捷按钮），更新 `nextAntiForgetAtMs` 并调度下一次防遗忘闹钟。
8. **`skipCurrentStep()` / `pauseCurrentStep()` / `resumeCurrentStep()` / `cancelRun()`**：保持 V1.0 语义并同步刷新小组件。

### 1.3 `AlarmScheduler` 接口与系统自愈机制

* **精准闹钟调度 (`AlarmManager`)**：
  * `RUNNING` 阶段结束闹钟：使用 `alarmManager.setAlarmClock(AlarmClockInfo(triggerAtMs, showIntent), operationIntent)`，确保 Doze 深度休眠下准时唤醒。
  * `WAITING_CONTINUE` 防遗忘闹钟：Android Doze 模式下 `setExactAndAllowWhileIdle` 受约 9 分钟最小间隔节流；因此当有效防遗忘间隔 `< 9 分钟`（如内置模板 3 分钟、5 分钟）时，使用 `setAlarmClock` 调度以保证准时；间隔 `>= 9 分钟` 时使用 `setExactAndAllowWhileIdle`（无精确闹钟权限时降级 `setAndAllowWhileIdle`）。
* **静态自愈广播 (`BootReceiver`)**：
  * 监听 `BOOT_COMPLETED`、`LOCKED_BOOT_COMPLETED`、`MY_PACKAGE_REPLACED`、`TIME_SET`、`TIMEZONE_CHANGED`、`SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED`。
  * 收到广播后，在 `goAsync()` 保护下调用 `restoreAfterSystemEvent()`：
    * `RUNNING`：`stepEndTimeMs > now` 则重设 `setAlarmClock`；已过期则立即补触发响铃。
    * `WAITING_CONTINUE`：恢复状态通知；若 `nextAntiForgetAtMs > now` 则按原时刻重设防遗忘闹钟，若已过期则在 `now + 10_000L` 顺延触发一次温和提醒。
    * 无论何种状态，最后均触发 `SeqAlarmGlanceWidget.requestUpdate(context)`，在重启或时间变更后重新换算 `Chronometer` 的 `elapsedRealtime` 基准。

### 1.4 通知渠道、响铃超时兜底与权限降级

* **三渠道隔离**：`CHANNEL_ALARM`（`IMPORTANCE_HIGH`，`setBypassDnd(true)`，音频由 `AlarmRingingService` 以 `USAGE_ALARM` 独立播放）、`CHANNEL_ANTI_FORGET`（`IMPORTANCE_HIGH`）、`CHANNEL_STATUS`（`IMPORTANCE_LOW`）。
* **Android 14+ `FullScreenIntent` 降级兜底**：响铃通知本身自带「知道了」与「延后 5 分钟」Action 按钮，即使系统未授予 `USE_FULL_SCREEN_INTENT`，用户仍可通过悬浮通知完成操作。
* **响铃超时自动静音**：`AlarmRingingService` 启动后开启 `maxRingingMinutes`（默认 3 分钟）超时协程，超时未操作自动停止音频与震动，保留闹钟通知等待确认。

---

## 2. V1.2 规格：内置场景模板与全屏响铃交互

### 2.1 内置预设模板数据 (`BuiltInTemplates.kt`)

在方案选择面板提供“内置场景模板库”一键复制添加：

1. **深度备考冲刺 (`EXAM_SPRINT`)**：防遗忘 `5 分钟` | `SLIDE_TO_DISMISS` | `45m 专注刷题 → 10m 离座休整 → 45m 错题复盘 → 15m 阶段总结`
2. **精细烹饪/烘焙 (`COOKING_FLOW`)**：防遗忘 `3 分钟` | `CHECKLIST_FIRST` | `15m 备菜腌制 → 40m 主火炖煮/一发 → 15m 翻面加辅料 → 10m 收汁出锅`
3. **用药与理疗护理 (`MEDICAL_CARE`)**：防遗忘 `10 分钟` | `CHECKLIST_FIRST` | `30m 餐后首剂用药 → 120m 局部护理/观察 → 240m 睡前巩固剂量`
4. **力量与康复训练 (`WORKOUT_INTERVAL`)**：防遗忘 `3 分钟` | `ONE_TAP` | `10m 动态热身 → 15m 主项训练组 → 3m 心率平复 → 10m 静态拉伸`

### 2.2 全屏响铃页 (`AlarmAlertActivity`) UI 规范

* 窗口标志：`setShowWhenLocked(true)` + `setTurnScreenOn(true)` + `FLAG_KEEP_SCREEN_ON`；**不调用** `KeyguardManager.requestDismissKeyguard()`，避免设密锁屏弹出密码框遮挡确认按钮。
* 信息布局（自上而下）：
  1. 顶部徽标：方案名称 + `第 X / N 阶段完成` + 实时已响铃时长。
  2. 核心行动卡片：展示已完成阶段时长、标题与大字号 `actionNote`；`CHECKLIST_FIRST` 模式下渲染可点击复选框，未勾选前确认按钮处于禁用态。
  3. 下一阶段预告卡片（存在下一段时显示）：展示下一段时长、标题及行动备注预览。
  4. 底部交互区：按 `dismissMode` 渲染「知道了」按钮或 `SlideToUnlockBar`（滑动 >= 85% 触发确认，未满回弹）；非试响模式附带小号「延后 5 分钟响铃」按钮。

---

## 3. V1.3 规格：分段视觉进度圆环与零常驻 Glance 小组件

### 3.1 Compose 分段弧形进度圆环 (`SegmentedSequenceRing`)

* 使用 `Canvas` 按各段时长比例分配弧度：
  * 仅 1 段时占满 `360°` 无间隙；多段时默认段间间隙 `4°`（段数过多时自动缩窄），并对每段设置最小可见弧度下限 `12°`（剩余角度按时长比例分配），防止悬殊比例下短段被圆角线帽吞没。
* 状态映射：已完成段 `primary` 实心弧；进行中段底轨 `surfaceVariant` + 实时进度 `primary` + 末端呼吸发光圆点（`0.45f..1.0f`）；`WAITING_CONTINUE` 当前段琥珀色 (`#F59E0B`) 慢速呼吸闪烁；未开始段 `surfaceVariant`。
* 性能与无障碍：仅在 `Lifecycle.State.STARTED` 且处于 `RUNNING` / `WAITING_CONTINUE` 时运行动画；当 `Settings.Global.ANIMATOR_DURATION_SCALE == 0f` 时关闭呼吸闪烁，切换为静态高对比度描边。

### 3.2 零常驻桌面小组件 (`SeqAlarmGlanceWidget`)

* 支持 `2×2`（紧凑）与 `4×1`（横向宽条）。
* **零进程常驻倒计时**：`RUNNING` 态通过 `AndroidRemoteViews` 嵌入 `widget_chronometer.xml`（`<Chronometer android:countDown="true" />`），按 `chronometerBase = SystemClock.elapsedRealtime() + (stepEndTimeMs - System.currentTimeMillis())` 推送给桌面进程自动倒计时；倒计时归零时由 `AlarmReceiver` 及时刷新小组件切换至 `RINGING` 态，避免 `Chronometer` 继续走负值。
* 状态驱动 `ActionCallback`：`RUNNING` 显示 `+5m`；`WAITING_CONTINUE` 高亮显示 `继续下一段`；`RINGING` 显示 `知道了`；`IDLE` / `COMPLETED` 显示 `一键启动`。

---

## 4. 验收标准与测试用例（Acceptance Criteria）

1. **进程被杀自愈测试**：启动 `10m → 10m` 序列，在 `RUNNING` 态通过 `adb shell am kill <package>`（或 `kill -9 <pid>`）模拟系统内存回收杀进程，等待倒计时结束，验证系统准时拉起 `AlarmAlertActivity` 且阶段索引与备注完整无误。（注：不可使用 `am force-stop`，因 Android 系统设计会在 force-stop 时主动清除应用全部 `AlarmManager` 闹钟。）
2. **时间篡改与重启自愈测试**：在 `RUNNING` 态将系统时间手动向前拨快 3 分钟，返回 App 与桌面小组件，验证剩余时间立即减少 3 分钟且底层的 `setAlarmClock` 随墙钟同步提前；重启设备后验证闹钟与小组件 `Chronometer` 基准自动恢复。
3. **防遗忘闭环测试**：在响铃页点击“知道了”进入 `WAITING_CONTINUE` 后熄屏静置，验证到达防遗忘间隔时系统准确触发防遗忘提醒（`< 9 分钟` 间隔亦准时触发），且达到上限次数后停止续约；点击桌面小组件“继续下一段”后，防遗忘闹钟立即取消且下一段倒计时正常启动。
4. **后台零常驻与功耗基线**：在 `RUNNING` 态熄屏运行期间，通过 `adb shell dumpsys meminfo` 验证无后台常驻 Service 内存占用，唤醒次数仅为阶段结束的精准唤醒。
