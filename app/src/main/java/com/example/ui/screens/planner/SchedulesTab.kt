package com.example.ui.screens.planner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.DateUtils
import com.example.domain.ScheduleBlock
import com.example.domain.Subject
import com.example.domain.WeeklySchedule
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.QuietCard
import com.example.ui.components.StatusBadge
import com.example.ui.components.SubjectColorDot
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.flow.flowOf

@Composable
internal fun SchedulesSectionContent(
    schedules: List<WeeklySchedule>,
    subjects: List<Subject>,
    viewModel: MainViewModel,
) {
    var selectedScheduleId by remember(schedules) {
        mutableStateOf(schedules.firstOrNull { it.isActive }?.id ?: schedules.firstOrNull()?.id)
    }
    var selectedDay by remember { mutableIntStateOf(DateUtils.currentDayOfWeekIso()) }
    var editingSchedule by remember { mutableStateOf<WeeklySchedule?>(null) }
    var duplicatingSchedule by remember { mutableStateOf<WeeklySchedule?>(null) }
    var deletingSchedule by remember { mutableStateOf<WeeklySchedule?>(null) }
    var editingBlock by remember { mutableStateOf<ScheduleBlock?>(null) }
    var showAddBlock by remember { mutableStateOf(false) }

    val selectedSchedule = schedules.find { it.id == selectedScheduleId } ?: schedules.firstOrNull()
    val allBlocks by remember(selectedSchedule?.id) {
        if (selectedSchedule == null) flowOf(emptyList())
        else viewModel.observeScheduleBlocks(selectedSchedule.id)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val blocksForDay = remember(allBlocks, selectedDay) {
        allBlocks.filter { it.dayOfWeek == selectedDay }
    }
    val overlappingIds = remember(blocksForDay) {
        findOverlappingBlockIds(blocksForDay)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            FilledTonalButton(
                onClick = { editingSchedule = WeeklySchedule(name = "") },
                modifier = Modifier
                    .height(48.dp)
                    .testTag("add_schedule_button"),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Nova agenda")
            }
        }

        if (schedules.isEmpty()) {
            EmptyStateView(
                icon = Icons.Rounded.Event,
                title = "Nenhuma agenda criada",
                subtitle = "Organize blocos por dia da semana com horários e metas opcionais.",
            )
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(schedules, key = { it.id }) { sch ->
                    FilterChip(
                        selected = selectedSchedule?.id == sch.id,
                        onClick = { selectedScheduleId = sch.id },
                        label = { Text(if (sch.isActive) "${sch.name} (Ativa)" else sch.name) },
                    )
                }
            }

            selectedSchedule?.let { sch ->
                QuietCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(sch.name, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                        if (sch.isActive) {
                            StatusBadge(
                                text = "Ativa",
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!sch.isActive) {
                            OutlinedButton(
                                onClick = { viewModel.setActiveSchedule(sch.id) },
                                modifier = Modifier.height(48.dp),
                            ) { Text("Ativar") }
                        }
                        FilledTonalButton(
                            onClick = { showAddBlock = true },
                            enabled = subjects.isNotEmpty(),
                            modifier = Modifier.height(48.dp),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Bloco")
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { editingSchedule = sch }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Editar agenda")
                        }
                        IconButton(onClick = { duplicatingSchedule = sch }) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicar agenda")
                        }
                        IconButton(onClick = { deletingSchedule = sch }) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Excluir agenda",
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items((1..7).toList()) { day ->
                        FilterChip(
                            selected = selectedDay == day,
                            onClick = { selectedDay = day },
                            label = { Text(DateUtils.dayOfWeekLabel(day)) },
                        )
                    }
                }

                if (blocksForDay.isEmpty()) {
                    Text(
                        "Nenhum bloco para ${DateUtils.dayOfWeekFullLabel(selectedDay)}.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    blocksForDay.forEach { block ->
                        val hasOverlap = block.id in overlappingIds
                        QuietCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                SubjectColorDot(
                                    token = block.subjectColorToken,
                                    size = 10.dp,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(block.subjectName, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        buildString {
                                            block.startTimeMinutes?.let {
                                                append("${DateUtils.formatTimeOfDay(it)} · ")
                                            }
                                            append("${block.targetMinutes} min")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (hasOverlap) {
                                        Spacer(Modifier.height(4.dp))
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(
                                                Icons.Rounded.Warning,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Text(
                                                "Horário sobreposto com outro bloco",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.error,
                                            )
                                        }
                                    }
                                }
                                IconButton(onClick = { editingBlock = block }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Editar bloco")
                                }
                                IconButton(onClick = { viewModel.deleteScheduleBlock(block.id) }) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Remover bloco",
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingSchedule?.let { initial ->
        ScheduleFormDialog(
            initial = initial,
            onSave = { updated, activate ->
                viewModel.saveSchedule(updated, activate = activate)
                editingSchedule = null
            },
            onDismiss = { editingSchedule = null },
        )
    }

    duplicatingSchedule?.let { source ->
        DuplicatePlanDialog(
            title = "Duplicar agenda",
            suggestedName = "${source.name} (cópia)",
            onConfirm = { newName ->
                viewModel.duplicateSchedule(source.id, newName)
                duplicatingSchedule = null
            },
            onDismiss = { duplicatingSchedule = null },
        )
    }

    deletingSchedule?.let { sch ->
        ConfirmDeleteDialog(
            title = "Excluir agenda?",
            message = "A agenda \"${sch.name}\" e todos os seus blocos serão excluídos.",
            onConfirm = {
                viewModel.deleteSchedule(sch.id)
                deletingSchedule = null
            },
            onDismiss = { deletingSchedule = null },
        )
    }

    if (showAddBlock && selectedSchedule != null && subjects.isNotEmpty()) {
        ScheduleBlockFormDialog(
            initial = ScheduleBlock(
                scheduleId = selectedSchedule.id,
                dayOfWeek = selectedDay,
                subjectId = subjects.first().id,
                targetMinutes = 60,
            ),
            subjects = subjects,
            existingDayBlocks = blocksForDay,
            onSave = {
                viewModel.saveScheduleBlock(it)
                showAddBlock = false
            },
            onDismiss = { showAddBlock = false },
        )
    }

    editingBlock?.let { block ->
        ScheduleBlockFormDialog(
            initial = block,
            subjects = subjects,
            existingDayBlocks = blocksForDay.filter { it.id != block.id },
            onSave = {
                viewModel.saveScheduleBlock(it)
                editingBlock = null
            },
            onDismiss = { editingBlock = null },
        )
    }
}

private fun findOverlappingBlockIds(blocks: List<ScheduleBlock>): Set<Long> {
    val timed = blocks.filter { it.startTimeMinutes != null }
    val overlapping = mutableSetOf<Long>()
    for (i in timed.indices) {
        val aStart = timed[i].startTimeMinutes!!
        val aEnd = aStart + timed[i].targetMinutes
        for (j in i + 1 until timed.size) {
            val bStart = timed[j].startTimeMinutes!!
            val bEnd = bStart + timed[j].targetMinutes
            if (aStart < bEnd && bStart < aEnd) {
                overlapping += timed[i].id
                overlapping += timed[j].id
            }
        }
    }
    return overlapping
}
