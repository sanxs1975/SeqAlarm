# 时序闹钟（SeqAlarm）

一款专为 Android 12–15 打造的**低内存多段自定义定时强提醒应用**，适合需要按自定义时间序列推进任务、且每段结束后必须由用户主动确认再继续的场景（例如 `30min → 1h → 1h → 1.5h → 1.5h`）。

## 核心特性

* **多套自定义时间序列**：支持保存多套提醒方案，每段时长可快捷点选或自定义小时/分钟，支持可选备注与上下调序。
* **系统闹钟级强提醒**：采用 `AlarmManager.setAlarmClock()` 调度，到点后拉起全屏锁屏提醒页，并通过闹钟音频流（`USAGE_ALARM`）循环响铃（可穿透静音/勿扰，支持 5 秒渐强）+ 持续规律震动。
* **「知道了」暂停 →「继续」才开始下一段**：单击「知道了」立即停铃停震并进入暂停态，绝不自动进入下一段计时，直到用户明确点击「继续下一段」。
* **防遗忘循环机制**：进入「等待继续」暂停态后默认每 15 分钟（可调 5 / 10 / 15 / 30 分钟或关闭）发送高优先级通知提醒，通知栏直接附带「继续下一段」和「取消本轮」快捷按钮。
* **极低内存与零后台常驻**：倒计时与防遗忘完全托管给系统 `AlarmManager`，切入后台或划掉卡片后零常驻进程，纯离线无网络权限，Release APK 约 2.4 MB。
* **三套视觉主题 + 浅/深色切换**：内置「冷静现代（靛蓝）」「温暖活力（琥珀橙）」「极简护眼（翡翠绿）」三套配色方案，支持跟随系统 / 浅色 / 深色模式。
* **国产 ROM 权限自检与试响**：内置通知、精准闹钟、锁屏全屏弹窗、电池白名单自检，针对小米（HyperOS/MIUI）、华为（HarmonyOS/EMUI）、OPPO、vivo 提供一键直达引导与「3 秒后试响测试」。

## 技术栈

* Kotlin 2.1 + Jetpack Compose + Material 3
* `AlarmManager` + `ForegroundService (mediaPlayback)` + `BroadcastReceiver`
* Jetpack DataStore Preferences + `kotlinx.serialization`
* `minSdk = 31`（Android 12） / `targetSdk = 35`（Android 15）

## 本地编译与签名

1. 克隆仓库后使用 Android Studio 打开，或直接在项目根目录运行：

```bash
./gradlew testDebugUnitTest assembleRelease
```

2. 如需为 Release 包配置自定义签名，可在项目根目录创建 `keystore.properties`（已被 `.gitignore` 忽略，不会入库）：

```properties
storeFile=../keystore/your-release.jks
storePassword=your_store_password
keyAlias=your_key_alias
keyPassword=your_key_password
```

若未提供 `keystore.properties`，`assembleRelease` 会正常编译未签名的 Release APK。
