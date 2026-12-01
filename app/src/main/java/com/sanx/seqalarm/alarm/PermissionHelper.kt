package com.sanx.seqalarm.alarm

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat

enum class OemBrand(val displayName: String, val guidance: String) {
    XIAOMI(
        "小米 / 红米 (HyperOS / MIUI)",
        "1. 在「其他权限」中开启「锁屏显示」和「后台弹出界面」\n2. 在「省电策略」中选择「无限制」，并开启「自启动」"
    ),
    HUAWEI(
        "华为 / 荣耀 (HarmonyOS / EMUI)",
        "1. 打开「应用启动管理」，关闭「自动管理」\n2. 手动开启「允许自启动」「允许后台活动」"
    ),
    OPPO(
        "OPPO / 一加 / 真我 (ColorOS)",
        "1. 在「应用信息 → 耗电管理」中开启「允许完全后台行为」\n2. 在「自启动」中允许本应用自启动"
    ),
    VIVO(
        "vivo / iQOO (OriginOS)",
        "1. 在「应用信息 → 电池」中选择「高耗电时允许后台运行」\n2. 在「权限」中开启「锁屏显示」与「后台弹出界面」"
    ),
    OTHER(
        "通用 Android 系统",
        "建议关闭电池优化限制，并确保通知、精准闹钟与锁屏显示权限已开启。"
    )
}

data class PermissionStatus(
    val hasNotification: Boolean,
    val canExactAlarm: Boolean,
    val canFullScreenIntent: Boolean,
    val ignoringBatteryOptimization: Boolean
) {
    val allCoreGranted: Boolean
        get() = hasNotification && canExactAlarm && canFullScreenIntent && ignoringBatteryOptimization
}

object PermissionHelper {

    fun detectOem(): OemBrand {
        val brand = "${Build.MANUFACTURER} ${Build.BRAND}".lowercase()
        return when {
            brand.contains("xiaomi") || brand.contains("redmi") || brand.contains("poco") -> OemBrand.XIAOMI
            brand.contains("huawei") || brand.contains("honor") -> OemBrand.HUAWEI
            brand.contains("oppo") || brand.contains("oneplus") || brand.contains("realme") -> OemBrand.OPPO
            brand.contains("vivo") || brand.contains("iqoo") -> OemBrand.VIVO
            else -> OemBrand.OTHER
        }
    }

    fun checkStatus(context: Context): PermissionStatus {
        val hasNotif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() ?: true
        } else {
            true
        }

        val canFullScreen = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            context.getSystemService(NotificationManager::class.java)?.canUseFullScreenIntent() ?: true
        } else {
            true
        }

        val ignoringBattery = context.getSystemService(PowerManager::class.java)
            ?.isIgnoringBatteryOptimizations(context.packageName) ?: true

        return PermissionStatus(
            hasNotification = hasNotif,
            canExactAlarm = canExact,
            canFullScreenIntent = canFullScreen,
            ignoringBatteryOptimization = ignoringBattery
        )
    }

    fun openNotificationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        launchWithFallback(context, intent)
    }

    fun openExactAlarmSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            launchWithFallback(context, intent)
        } else {
            openAppDetails(context)
        }
    }

    fun openFullScreenIntentSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val intent = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            launchWithFallback(context, intent)
        } else {
            openAppDetails(context)
        }
    }

    fun openBatteryOptimizationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        launchWithFallback(context, intent)
    }

    fun openOemPermissionSettings(context: Context, oem: OemBrand) {
        val candidates: List<Intent> = when (oem) {
            OemBrand.XIAOMI -> listOf(
                Intent("miui.intent.action.APP_PERM_EDITOR").apply {
                    setClassName(
                        "com.miui.securitycenter",
                        "com.miui.permcenter.permissions.PermissionsEditorActivity"
                    )
                    putExtra("extra_pkgname", context.packageName)
                },
                Intent("miui.intent.action.APP_PERM_EDITOR").apply {
                    putExtra("extra_pkgname", context.packageName)
                }
            )
            OemBrand.HUAWEI -> listOf(
                Intent().apply {
                    component = ComponentName(
                        "com.huawei.systemmanager",
                        "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"
                    )
                },
                Intent().apply {
                    component = ComponentName(
                        "com.huawei.systemmanager",
                        "com.huawei.systemmanager.optimize.process.ProtectActivity"
                    )
                }
            )
            OemBrand.OPPO -> listOf(
                Intent().apply {
                    component = ComponentName(
                        "com.coloros.safecenter",
                        "com.coloros.safecenter.permission.startup.StartupAppListActivity"
                    )
                },
                Intent().apply {
                    component = ComponentName(
                        "com.oplus.safecenter",
                        "com.oplus.safecenter.permission.startup.StartupAppListActivity"
                    )
                }
            )
            OemBrand.VIVO -> listOf(
                Intent().apply {
                    component = ComponentName(
                        "com.iqoo.secure",
                        "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager"
                    )
                },
                Intent().apply {
                    component = ComponentName(
                        "com.vivo.permissionmanager",
                        "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"
                    )
                }
            )
            OemBrand.OTHER -> emptyList()
        }

        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val ok = runCatching {
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (ok) return
        }
        openAppDetails(context)
    }

    fun openXiaomiAutoStart(context: Context) {
        val intent = Intent().apply {
            component = ComponentName(
                "com.miui.securitycenter",
                "com.miui.permcenter.autostart.AutoStartManagementActivity"
            )
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        launchWithFallback(context, intent)
    }

    fun openAppDetails(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    private fun launchWithFallback(context: Context, intent: Intent) {
        val ok = runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        if (!ok) {
            openAppDetails(context)
        }
    }
}
