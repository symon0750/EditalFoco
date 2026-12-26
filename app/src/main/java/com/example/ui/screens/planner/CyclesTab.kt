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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.CycleItem
import com.example.domain.StudyCycle
import com.example.domain.Subject
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.QuietCard
import com.example.ui.components.StatusBadge
import com.example.ui.components.SubjectColorDot
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.flow.flowOf

@Composable
internal fun CyclesSectionContent(
    cycles: List<StudyCycle>,
    subjects: List<Subject>,
    viewModel: MainViewModel,
) {
    var selectedCycleId by remember(cycles) {
        mutableStateOf(cycles.firstOrNull { it.isActive }?.id ?: cycles.firstOrNull()?.id)
    }
    var showCycleDialog by remember { mutableStateOf<StudyCycle?>(null) }
    var showDuplicateDialog by remember { mutableStateOf<StudyCycle?>(null) }
    var showDeleteCycle by remember { mutableStateOf<StudyCycle?>(null) }
    var editingItem by remember { mutableStateOf<CycleItem?>(null) }
    var showAddItem by remember { mutableStateOf(false) }

    val selectedCycle = cycles.find { it.id == selectedCycleId } ?: cycles.firstOrNull()
    val cycleItems by remember(selectedCycle?.id) {
        if (selectedCycle == null) flowOf(emptyList())
        else viewModel.observeCycleItems(selectedCycle.id)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            FilledTonalButton(
                onClick = { showCycleDialog = StudyCycle(name = "") },
                modifier = Modifier
                    .height(48.dp)
                    .testTag("add_cycle_button"),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Novo ciclo")
            }
        }

        if (cycles.isEmpty()) {
            EmptyStateView(
                icon = Icons.Rounded.Autorenew,
                title = "Nenhum ciclo criado",
                subtitle = "Crie um ciclo rotativo com suas disciplinas e metas em minutos.",
            )
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(cycles, key = { it.id }) { cycle ->
                    FilterChip(
                        selected = selectedCycle?.id == cycle.id,
                        onClick = { selectedCycleId = cycle.id },
                        label = { Text(if (cycle.isActive) "${cycle.name} (Ativo)" else cycle.name) },
                    )
                }
            }

            selectedCycle?.let { cycle ->
                QuietCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(cycle.name, style = MaterialTheme.typography.titleLarge)
                            Text(
                                "Voltas concluídas: ${cycle.completedLaps}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (cycle.isActive) {
                            StatusBadge(
                                text = "Ativo",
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
                        if (!cycle.isActive) {
                            OutlinedButton(
                                onClick = { viewModel.setActiveCycle(cycle.id) },
                                modifier = Modifier.height(48.dp),
                            ) {
                                Text("Ativar")
                            }
                        }
                        FilledTonalButton(
                            onClick = { showAddItem = true },
                            enabled = subjects.isNotEmpty(),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("add_cycle_item_button"),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Disciplina")
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { showCycleDialog = cycle }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Editar ciclo")
                        }
                        IconButton(onClick = { showDuplicateDialog = cycle }) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicar ciclo")
                        }
                        IconButton(onClick = { showDeleteCycle = cycle }) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Excluir ciclo",
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }

                if (cycleItems.isEmpty()) {
                    Text(
                        text = if (subjects.isEmpty()) {
                            "Cadastre disciplinas na seção Disciplinas para montar seu ciclo."
                        } else {
                            "Adicione disciplinas para começar a girar este ciclo."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    cycleItems.forEach { item ->
                        val isCurrent = cycleItems.getOrNull(cycle.currentIndex.coerceIn(0, cycleItems.lastIndex))?.id == item.id
                        val pct = (item.accumulatedMinutes.toFloat() / item.targetMinutes.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                        QuietCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                SubjectColorDot(
                                    token = item.subjectColorToken,
                                    size = 10.dp,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(item.subjectName, style = MaterialTheme.typography.titleMedium)
                                        if (isCurrent) {
                                            StatusBadge(
                                                text = "Próximo",
                                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                            )
                                        }
                                    }
                                    Text(
                                        "${item.accumulatedMinutes}/${item.targetMinutes} min nesta volta",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { pct },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(CircleShape),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                IconButton(onClick = { viewModel.moveCycleItem(cycle.id, item.id, -1) }) {
                                    Icon(Icons.Rounded.ArrowUpward, contentDescription = "Subir")
                                }
                                IconButton(onClick = { viewModel.moveCycleItem(cycle.id, item.id, 1) }) {
                                    Icon(Icons.Rounded.ArrowDownward, contentDescription = "Descer")
                                }
                                IconButton(onClick = { editingItem = item }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Editar item")
                                }
                                IconButton(onClick = { viewModel.deleteCycleItem(item.id) }) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Remover item",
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

    showCycleDialog?.let { initial ->
        CycleFormDialog(
            initial = initial,
            onSave = { updated, activate ->
                viewModel.saveCycle(updated, activate = activate)
                showCycleDialog = null
            },
            onDismiss = { showCycleDialog = null },
        )
    }

    showDuplicateDialog?.let { source ->
        DuplicatePlanDialog(
            title = "Duplicar ciclo",
            suggestedName = "${source.name} (cópia)",
            onConfirm = { newName ->
                viewModel.duplicateCycle(source.id, newName)
                showDuplicateDialog = null
            },
            onDismiss = { showDuplicateDialog = null },
        )
    }

    showDeleteCycle?.let { cycle ->
        ConfirmDeleteDialog(
            title = "Excluir ciclo?",
            message = "O ciclo \"${cycle.name}\" e seus itens serão removidos. Sessões já salvas permanecem no histórico.",
            onConfirm = {
                viewModel.deleteCycle(cycle.id)
                showDeleteCycle = null
            },
            onDismiss = { showDeleteCycle = null },
        )
    }

    if (showAddItem && selectedCycle != null && subjects.isNotEmpty()) {
        CycleItemFormDialog(
            initial = CycleItem(
                cycleId = selectedCycle.id,
                subjectId = subjects.first().id,
                targetMinutes = 60,
            ),
            subjects = subjects,
            onSave = {
                viewModel.saveCycleItem(it)
                showAddItem = false
            },
            onDismiss = { showAddItem = false },
        )
    }

    editingItem?.let { item ->
        CycleItemFormDialog(
            initial = item,
            subjects = subjects,
            onSave = {
                viewModel.saveCycleItem(it)
                editingItem = null
            },
            onDismiss = { editingItem = null },
        )
    }
}
