package com.sanx.seqalarm.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sanx.seqalarm.data.BuiltInTemplates
import com.sanx.seqalarm.domain.DurationFormatter
import com.sanx.seqalarm.model.ReminderPlan
import com.sanx.seqalarm.ui.theme.LocalSeqAlarmExtras

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlansSheet(
    plans: List<ReminderPlan>,
    selectedPlanId: String,
    isLockedByActiveRun: Boolean,
    onDismiss: () -> Unit,
    onSelectPlan: (ReminderPlan) -> Unit,
    onEditPlan: (ReminderPlan) -> Unit,
    onDuplicatePlan: (ReminderPlan) -> Unit,
    onDeletePlan: (ReminderPlan) -> Unit,
    onCreateNewPlan: () -> Unit,
    onAddFromTemplate: (ReminderPlan) -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "我的提醒方案",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Button(
                    onClick = onCreateNewPlan,
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("新建方案")
                }
            }

            if (isLockedByActiveRun) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "当前有方案正在运行，切换方案前请先取消本轮。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LocalSeqAlarmExtras.current.waitingAccent
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(plans, key = { it.id }) { plan ->
                    val isSelected = plan.id == selectedPlanId
                    val preview = plan.steps.joinToString(" → ") {
                        DurationFormatter.formatShortChip(it.durationMinutes)
                    }

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) MaterialTheme.colorScheme.primary else LocalSeqAlarmExtras.current.cardBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !isLockedByActiveRun) {
                                onSelectPlan(plan)
                                onDismiss()
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(end = 6.dp)
                                        )
                                    }
                                    Text(
                                        text = plan.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "$preview（共 ${DurationFormatter.formatMinutes(plan.totalMinutes)}）",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            IconButton(onClick = { onEditPlan(plan) }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "编辑")
                            }
                            IconButton(onClick = { onDuplicatePlan(plan) }) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "复制")
                            }
                            if (plans.size > 1) {
                                IconButton(onClick = { onDeletePlan(plan) }) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "删除",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "templates_header") {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "内置场景模板库（点击一键添加）",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                items(BuiltInTemplates.all, key = { it.id }) { tpl ->
                    val tplPreview = tpl.steps.joinToString(" → ") {
                        DurationFormatter.formatShortChip(it.durationMinutes)
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f),
                        border = BorderStroke(1.dp, LocalSeqAlarmExtras.current.cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !isLockedByActiveRun) {
                                onAddFromTemplate(tpl)
                                onDismiss()
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = tpl.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer
                                    ) {
                                        Text(
                                            text = tpl.dismissMode.displayName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "$tplPreview（共 ${DurationFormatter.formatMinutes(tpl.totalMinutes)}）",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "添加模板",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}
