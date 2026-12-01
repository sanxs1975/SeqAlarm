package com.sanx.seqalarm.ui

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sanx.seqalarm.alarm.OemBrand
import com.sanx.seqalarm.alarm.PermissionHelper
import com.sanx.seqalarm.model.AppSettings
import com.sanx.seqalarm.model.AppThemeStyle
import com.sanx.seqalarm.model.AppearanceMode
import com.sanx.seqalarm.ui.theme.LocalSeqAlarmExtras
import com.sanx.seqalarm.ui.theme.themePreviewPrimary
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onScheduleTestAlarm: () -> Unit,
    onRequestPostNotification: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var permStatus by remember { mutableStateOf(PermissionHelper.checkStatus(context)) }
    val oem = remember { PermissionHelper.detectOem() }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permStatus = PermissionHelper.checkStatus(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val ringtoneLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            onUpdateSettings { it.copy(ringtoneUri = uri?.toString()) }
        }
    }

    val ringtoneName = remember(settings.ringtoneUri) {
        val uri = settings.ringtoneUri?.let { Uri.parse(it) }
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        runCatching {
            RingtoneManager.getRingtone(context, uri)?.getTitle(context)
        }.getOrNull() ?: "系统默认闹钟铃声"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("设置与提醒保障") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Visual Theme
            item {
                SectionCard(title = "视觉主题与外观") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AppThemeStyle.entries.forEach { style ->
                            val selected = settings.themeStyle == style
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        onUpdateSettings { it.copy(themeStyle = style) }
                                    },
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                },
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        LocalSeqAlarmExtras.current.cardBorder
                                    }
                                )
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(themePreviewPrimary(style))
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = style.displayName,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AppearanceMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.appearanceMode == mode,
                                onClick = {
                                    onUpdateSettings { it.copy(appearanceMode = mode) }
                                },
                                label = { Text(mode.displayName) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // 2. Strong Alarm Audio & Vibration
            item {
                SectionCard(title = "强提醒铃声与震动") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                val pickerIntent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                    putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                                    putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "选择闹钟铃声")
                                    putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                                    putExtra(
                                        RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                                        settings.ringtoneUri?.let { Uri.parse(it) }
                                            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                                    )
                                }
                                ringtoneLauncher.launch(pickerIntent)
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("闹钟铃声（可穿透静音）", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = ringtoneName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = "更换",
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("闹钟音量", style = MaterialTheme.typography.bodyLarge)
                        Text("${settings.volumePercent}%", style = MaterialTheme.typography.titleMedium)
                    }
                    Slider(
                        value = settings.volumePercent.toFloat(),
                        onValueChange = { v ->
                            onUpdateSettings { it.copy(volumePercent = v.roundToInt().coerceIn(20, 100)) }
                        },
                        valueRange = 20f..100f
                    )

                    SwitchRow(
                        title = "5 秒渐强音量",
                        subtitle = "避免突然最大声吓一跳，5 秒内升至设定音量",
                        checked = settings.rampUpVolume,
                        onCheckedChange = { checked ->
                            onUpdateSettings { it.copy(rampUpVolume = checked) }
                        }
                    )

                    SwitchRow(
                        title = "持续强震动",
                        subtitle = "响铃时同步持续震动，直到点击「知道了」",
                        checked = settings.vibrateEnabled,
                        onCheckedChange = { checked ->
                            onUpdateSettings { it.copy(vibrateEnabled = checked) }
                        }
                    )
                }
            }

            // 3. Anti-Forget
            item {
                SectionCard(title = "防遗忘机制（暂停后防漏接）") {
                    SwitchRow(
                        title = "开启防遗忘提醒",
                        subtitle = "点击「知道了」暂停后，若未点「继续」或「取消」，将定期再次提醒",
                        checked = settings.antiForgetEnabled,
                        onCheckedChange = { checked ->
                            onUpdateSettings { it.copy(antiForgetEnabled = checked) }
                        }
                    )

                    if (settings.antiForgetEnabled) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "防遗忘提醒间隔",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        val intervals = listOf(5, 10, 15, 30)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            intervals.forEach { mins ->
                                FilterChip(
                                    selected = settings.antiForgetIntervalMinutes == mins,
                                    onClick = {
                                        onUpdateSettings { it.copy(antiForgetIntervalMinutes = mins) }
                                    },
                                    label = { Text("${mins}分") },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // 4. Reliability Self-Check & 3s Test
            item {
                SectionCard(title = "提醒可靠性自检（Android 12–15）") {
                    PermissionRow(
                        title = "通知权限",
                        granted = permStatus.hasNotification,
                        onFix = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                onRequestPostNotification()
                            }
                            PermissionHelper.openNotificationSettings(context)
                        }
                    )
                    PermissionRow(
                        title = "精准闹钟权限",
                        granted = permStatus.canExactAlarm,
                        onFix = { PermissionHelper.openExactAlarmSettings(context) }
                    )
                    PermissionRow(
                        title = "锁屏全屏弹窗权限",
                        granted = permStatus.canFullScreenIntent,
                        onFix = { PermissionHelper.openFullScreenIntentSettings(context) }
                    )
                    PermissionRow(
                        title = "忽略电池优化（防后台杀进程）",
                        granted = permStatus.ignoringBatteryOptimization,
                        onFix = { PermissionHelper.openBatteryOptimizationSettings(context) }
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "本机适配：${oem.displayName}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = oem.guidance,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { PermissionHelper.openOemPermissionSettings(context, oem) },
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Text("去系统权限页")
                                }
                                if (oem == OemBrand.XIAOMI) {
                                    OutlinedButton(
                                        onClick = { PermissionHelper.openXiaomiAutoStart(context) },
                                        shape = RoundedCornerShape(999.dp)
                                    ) {
                                        Text("小米自启动")
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Button(
                        onClick = {
                            onScheduleTestAlarm()
                            Toast.makeText(context, "3 秒后响铃，现在可以锁屏测试强提醒", Toast.LENGTH_LONG).show()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("3 秒后试响测试（可锁屏验证）")
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, LocalSeqAlarmExtras.current.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun PermissionRow(
    title: String,
    granted: Boolean,
    onFix: () -> Unit
) {
    val extras = LocalSeqAlarmExtras.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
            contentDescription = null,
            tint = if (granted) extras.successAccent else extras.waitingAccent,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f)
        )
        if (granted) {
            Text(
                text = "已开启",
                style = MaterialTheme.typography.bodyMedium,
                color = extras.successAccent
            )
        } else {
            TextButton(onClick = onFix) {
                Text("去开启")
            }
        }
    }
}
