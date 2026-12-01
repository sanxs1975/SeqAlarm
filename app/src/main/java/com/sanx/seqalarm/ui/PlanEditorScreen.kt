package com.sanx.seqalarm.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.sanx.seqalarm.domain.DurationFormatter
import com.sanx.seqalarm.model.DismissMode
import com.sanx.seqalarm.model.IntervalStep
import com.sanx.seqalarm.model.ReminderPlan
import com.sanx.seqalarm.ui.theme.LocalSeqAlarmExtras
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanEditorScreen(
    initialPlan: ReminderPlan?,
    onBack: () -> Unit,
    onSave: (ReminderPlan) -> Unit
) {
    var planName by remember {
        mutableStateOf(initialPlan?.name ?: "自定义方案")
    }
    var dismissMode by remember {
        mutableStateOf(initialPlan?.dismissMode ?: DismissMode.ONE_TAP)
    }
    val steps = remember {
        mutableStateListOf<IntervalStep>().apply {
            if (initialPlan != null && initialPlan.steps.isNotEmpty()) {
                addAll(initialPlan.steps)
            } else {
                add(IntervalStep(durationMinutes = 30, label = "第一段"))
                add(IntervalStep(durationMinutes = 60, label = "第二段"))
            }
        }
    }

    var showCustomDialog by remember { mutableStateOf(false) }

    val quickMinutes = listOf(5, 15, 30, 45, 60, 90, 120)
    val totalMinutes = steps.sumOf { it.durationMinutes }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (initialPlan == null) "新建方案" else "编辑方案") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    Button(
                        enabled = planName.isNotBlank() && steps.isNotEmpty(),
                        onClick = {
                            val saved = ReminderPlan(
                                id = initialPlan?.id ?: UUID.randomUUID().toString(),
                                name = planName.trim(),
                                steps = steps.toList(),
                                updatedAtMs = System.currentTimeMillis(),
                                category = initialPlan?.category ?: "CUSTOM",
                                dismissMode = dismissMode,
                                antiForgetIntervalMinutesOverride = initialPlan?.antiForgetIntervalMinutesOverride
                            )
                            onSave(saved)
                        },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.padding(end = 12.dp)
                    ) {
                        Text("保存")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 20.dp)
        ) {
            OutlinedTextField(
                value = planName,
                onValueChange = { planName = it },
                label = { Text("方案名称") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "响铃确认模式",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DismissMode.entries.forEach { mode ->
                    FilterChip(
                        selected = dismissMode == mode,
                        onClick = { dismissMode = mode },
                        label = { Text(mode.displayName) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "点击快捷添加一段",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                quickMinutes.forEach { mins ->
                    FilterChip(
                        selected = false,
                        onClick = {
                            steps.add(
                                IntervalStep(
                                    durationMinutes = mins,
                                    label = ""
                                )
                            )
                        },
                        label = { Text("+ ${DurationFormatter.formatShortChip(mins)}") }
                    )
                }
                FilterChip(
                    selected = false,
                    onClick = { showCustomDialog = true },
                    leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                    label = { Text("自定义") }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "已添加 ${steps.size} 段",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "总时长：${DurationFormatter.formatMinutes(totalMinutes)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(steps, key = { _, step -> step.id }) { index, step ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, LocalSeqAlarmExtras.current.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "第 ${index + 1} 段 · ${DurationFormatter.formatMinutes(step.durationMinutes)}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Row {
                                    IconButton(
                                        enabled = index > 0,
                                        onClick = {
                                            val item = steps.removeAt(index)
                                            steps.add(index - 1, item)
                                        }
                                    ) {
                                        Icon(Icons.Rounded.ArrowUpward, contentDescription = "上移")
                                    }
                                    IconButton(
                                        enabled = index < steps.lastIndex,
                                        onClick = {
                                            val item = steps.removeAt(index)
                                            steps.add(index + 1, item)
                                        }
                                    ) {
                                        Icon(Icons.Rounded.ArrowDownward, contentDescription = "下移")
                                    }
                                    IconButton(
                                        enabled = steps.size > 1,
                                        onClick = { steps.removeAt(index) }
                                    ) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "删除",
                                            tint = if (steps.size > 1) {
                                                MaterialTheme.colorScheme.error
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                                            }
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = step.label,
                                onValueChange = { newLabel ->
                                    steps[index] = step.copy(label = newLabel)
                                },
                                label = { Text("阶段标题（选填，例如：专注刷题）") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            OutlinedTextField(
                                value = step.actionNote,
                                onValueChange = { newNote ->
                                    steps[index] = step.copy(actionNote = newNote)
                                },
                                label = { Text("行动备注（到点时重点提示，选填）") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCustomDialog) {
        CustomDurationDialog(
            onDismiss = { showCustomDialog = false },
            onConfirm = { totalMins ->
                steps.add(IntervalStep(durationMinutes = totalMins, label = ""))
                showCustomDialog = false
            }
        )
    }
}

@Composable
private fun CustomDurationDialog(
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    var hoursText by remember { mutableStateOf("0") }
    var minutesText by remember { mutableStateOf("20") }

    val hours = hoursText.toIntOrNull()?.coerceIn(0, 23) ?: 0
    val mins = minutesText.toIntOrNull()?.coerceIn(0, 59) ?: 0
    val total = hours * 60 + mins

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("自定义间隔时长") },
        text = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = hoursText,
                    onValueChange = { if (it.length <= 2) hoursText = it.filter(Char::isDigit) },
                    label = { Text("小时") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = minutesText,
                    onValueChange = { if (it.length <= 2) minutesText = it.filter(Char::isDigit) },
                    label = { Text("分钟") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
        },
        confirmButton = {
            Button(
                enabled = total >= 1,
                onClick = { onConfirm(total) }
            ) {
                Text("添加")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}
