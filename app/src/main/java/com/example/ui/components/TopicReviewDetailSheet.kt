package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.DateUtils
import com.example.domain.ReviewSequenceCalculator
import com.example.domain.ReviewStatus
import com.example.domain.ReviewTask
import com.example.domain.Subject
import com.example.domain.Topic
import com.example.ui.theme.LocalSemanticColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopicReviewDetailSheet(
    topic: Topic,
    subject: Subject?,
    tasks: List<ReviewTask>,
    todayEpochDay: Long,
    onSaveIntervals: (List<Int>) -> Unit,
    onScheduleReview: () -> Unit,
    onCompleteTask: (Long) -> Unit,
    onSnoozeTask: (Long, Int) -> Unit,
    onSkipTask: (Long) -> Unit,
    onDeleteTask: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sem = LocalSemanticColors.current

    val savedIntervals = remember(topic.reviewIntervalsCsv) {
        ReviewSequenceCalculator.parseValidIntervalsCsv(topic.reviewIntervalsCsv).toSet()
    }
    var selectedIntervals by remember(topic.id, topic.reviewIntervalsCsv) {
        mutableStateOf(savedIntervals)
    }
    var deletingTask by remember { mutableStateOf<ReviewTask?>(null) }

    val pendingTasks = remember(tasks) {
        tasks.filter { it.status == ReviewStatus.PENDING }.sortedBy { it.dueDateEpochDay }
    }
    val historyTasks = remember(tasks) {
        tasks.filter { it.status != ReviewStatus.PENDING }
            .sortedByDescending { it.completedAtMillis ?: (it.dueDateEpochDay * 86_400_000L) }
    }
    val completedCount = remember(historyTasks) {
        historyTasks.count { it.status == ReviewStatus.COMPLETED }
    }
    val selectionCsv = remember(selectedIntervals) {
        ReviewSequenceCalculator.formatIntervalsCsv(selectedIntervals)
    }
    val preview = remember(selectionCsv) {
        ReviewSequenceCalculator.previewSequence(selectionCsv)
    }
    val hasChanges = selectedIntervals != savedIntervals

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("topic_review_detail_sheet"),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header with topic title and subject context
            item(key = "header") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = topic.title,
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SubjectColorDot(
                            token = subject?.colorToken ?: "primary",
                            size = 10.dp,
                            surfaceColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        )
                        Text(
                            text = subject?.name ?: "Sem disciplina",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text("·", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "$completedCount concluída(s)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Next pending review(s)
            item(key = "pending_header") {
                Text("Próxima revisão", style = MaterialTheme.typography.titleMedium)
            }
            if (pendingTasks.isEmpty()) {
                item(key = "pending_empty") {
                    QuietCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Nenhuma revisão pendente.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            FilledTonalButton(
                                onClick = onScheduleReview,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("topic_detail_schedule_button"),
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Agendar")
                            }
                        }
                    }
                }
            } else {
                items(items = pendingTasks, key = { "pending_${it.id}" }) { task ->
                    val isOverdue = task.dueDateEpochDay < todayEpochDay
                    val isToday = task.dueDateEpochDay == todayEpochDay
                    QuietCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = DateUtils.formatDateBr(task.dueDateEpochDay),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = "Etapa ${task.stageIndex + 1} · D+${task.intervalDays}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            StatusBadge(
                                text = when {
                                    isOverdue -> "Atrasada"
                                    isToday -> "Hoje"
                                    else -> "Agendada"
                                },
                                containerColor = when {
                                    isOverdue -> sem.warningContainer
                                    isToday -> MaterialTheme.colorScheme.primaryContainer
                                    else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                contentColor = when {
                                    isOverdue -> sem.warning
                                    isToday -> MaterialTheme.colorScheme.onPrimaryContainer
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.End,
                        ) {
                            IconButton(
                                onClick = { onCompleteTask(task.id) },
                                modifier = Modifier.testTag("topic_detail_complete_task_${task.id}"),
                            ) {
                                Icon(Icons.Rounded.Check, contentDescription = "Concluir revisão")
                            }
                            IconButton(onClick = { onSnoozeTask(task.id, 1) }) {
                                Icon(Icons.Rounded.Snooze, contentDescription = "Adiar revisão em 1 dia")
                            }
                            IconButton(onClick = { onSkipTask(task.id) }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Ignorar revisão")
                            }
                            IconButton(onClick = { deletingTask = task }) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Excluir revisão",
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }

            item(key = "intervals_divider") {
                HorizontalDivider()
            }

            // Individual 4x3 interval grid
            item(key = "intervals_section") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Intervalos deste assunto", style = MaterialTheme.typography.titleMedium)
                    ReviewIntervalsGrid(
                        selectedIntervals = selectedIntervals,
                        onToggleInterval = { days ->
                            selectedIntervals = if (days in selectedIntervals) {
                                selectedIntervals - days
                            } else {
                                selectedIntervals + days
                            }
                        },
                    )
                    if (preview.isNotEmpty()) {
                        Text(
                            text = "Sequência: $preview",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("topic_detail_preview_text"),
                        )
                    } else {
                        Text(
                            text = "Nenhum intervalo selecionado. Revisões concluídas mantêm o histórico, mas nenhuma próxima revisão será criada automaticamente.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("topic_detail_empty_hint"),
                        )
                    }
                    if (pendingTasks.isNotEmpty() && hasChanges) {
                        Text(
                            text = "A revisão pendente mantém sua data atual. Os novos intervalos valem a partir da próxima etapa.",
                            style = MaterialTheme.typography.bodySmall,
                            color = sem.warning,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = onScheduleReview,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("topic_detail_add_manual_button"),
                        ) {
                            Text("Agendar")
                        }
                        Button(
                            onClick = { onSaveIntervals(selectedIntervals.toList()) },
                            enabled = hasChanges,
                            modifier = Modifier
                                .weight(1.3f)
                                .height(48.dp)
                                .testTag("topic_detail_save_intervals_button"),
                        ) {
                            Text("Salvar intervalos")
                        }
                    }
                }
            }

            // History section
            if (historyTasks.isNotEmpty()) {
                item(key = "history_divider") {
                    HorizontalDivider()
                }
                item(key = "history_header") {
                    Text("Histórico (${historyTasks.size})", style = MaterialTheme.typography.titleMedium)
                }
                items(items = historyTasks, key = { "history_${it.id}" }) { task ->
                    QuietCard(modifier = Modifier.testTag("topic_detail_history_task_${task.id}")) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${DateUtils.formatDateBr(task.dueDateEpochDay)} · Etapa ${task.stageIndex + 1} (D+${task.intervalDays})",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                val doneLabel = task.completedAtMillis?.let {
                                    "${task.status.label} em ${DateUtils.formatMillisToDateBr(it)}"
                                } ?: task.status.label
                                Text(
                                    text = doneLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { deletingTask = task }) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Excluir registro",
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    deletingTask?.let { task ->
        ConfirmDeleteDialog(
            title = "Excluir revisão?",
            message = "O registro de ${DateUtils.formatDateBr(task.dueDateEpochDay)} será removido.",
            onConfirm = {
                onDeleteTask(task.id)
                deletingTask = null
            },
            onDismiss = { deletingTask = null },
        )
    }
}
