package com.example.ui.screens.planner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.CycleItem
import com.example.domain.DateUtils
import com.example.domain.ScheduleBlock
import com.example.domain.StudyCycle
import com.example.domain.Subject
import com.example.domain.WeeklySchedule

@Composable
internal fun CycleFormDialog(
    initial: StudyCycle,
    onSave: (StudyCycle, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember(initial) { mutableStateOf(initial.name) }
    var activate by remember(initial) { mutableStateOf(initial.isActive) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == 0L) "Novo ciclo" else "Editar ciclo") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nome do ciclo") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Definir como ciclo ativo", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = activate, onCheckedChange = { activate = it })
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(initial.copy(name = name), activate) },
                enabled = name.isNotBlank(),
            ) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CycleItemFormDialog(
    initial: CycleItem,
    subjects: List<Subject>,
    onSave: (CycleItem) -> Unit,
    onDismiss: () -> Unit,
) {
    var subjectId by remember(initial) { mutableStateOf(initial.subjectId) }
    var minutesText by remember(initial) { mutableStateOf(initial.targetMinutes.toString()) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == 0L) "Adicionar disciplina ao ciclo" else "Editar item do ciclo") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Disciplina", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    subjects.forEach { s ->
                        FilterChip(
                            selected = subjectId == s.id,
                            onClick = { subjectId = s.id },
                            label = { Text(s.name) },
                        )
                    }
                }
                OutlinedTextField(
                    value = minutesText,
                    onValueChange = { minutesText = it.filter(Char::isDigit) },
                    label = { Text("Meta em minutos (5–600)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val m = minutesText.toIntOrNull()
                    if (m == null || m !in 5..600) {
                        error = "Informe entre 5 e 600 minutos."
                        return@TextButton
                    }
                    onSave(initial.copy(subjectId = subjectId, targetMinutes = m))
                },
            ) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
internal fun ScheduleFormDialog(
    initial: WeeklySchedule,
    onSave: (WeeklySchedule, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember(initial) { mutableStateOf(initial.name) }
    var activate by remember(initial) { mutableStateOf(initial.isActive) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == 0L) "Nova agenda semanal" else "Editar agenda") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nome da agenda") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Definir como agenda ativa", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = activate, onCheckedChange = { activate = it })
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(initial.copy(name = name), activate) },
                enabled = name.isNotBlank(),
            ) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScheduleBlockFormDialog(
    initial: ScheduleBlock,
    subjects: List<Subject>,
    existingDayBlocks: List<ScheduleBlock>,
    onSave: (ScheduleBlock) -> Unit,
    onDismiss: () -> Unit,
) {
    var day by remember(initial) { mutableIntStateOf(initial.dayOfWeek) }
    var subjectId by remember(initial) { mutableStateOf(initial.subjectId) }
    var minutesText by remember(initial) { mutableStateOf(initial.targetMinutes.toString()) }
    var startTimeText by remember(initial) {
        mutableStateOf(initial.startTimeMinutes?.let { DateUtils.formatTimeOfDay(it) } ?: "")
    }
    var error by remember { mutableStateOf<String?>(null) }

    val parsedStart = remember(startTimeText) { DateUtils.parseHhMm(startTimeText) }
    val parsedMinutes = remember(minutesText) { minutesText.toIntOrNull() }
    val overlaps = remember(day, parsedStart, parsedMinutes, existingDayBlocks) {
        if (parsedStart == null || parsedMinutes == null || parsedMinutes <= 0) false
        else existingDayBlocks.any { b ->
            b.dayOfWeek == day && b.startTimeMinutes != null &&
                parsedStart < (b.startTimeMinutes!! + b.targetMinutes) &&
                b.startTimeMinutes!! < (parsedStart + parsedMinutes)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == 0L) "Novo bloco" else "Editar bloco") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Dia", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    (1..7).forEach { d ->
                        FilterChip(selected = day == d, onClick = { day = d }, label = { Text(DateUtils.dayOfWeekLabel(d)) })
                    }
                }
                Text("Disciplina", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    subjects.forEach { s ->
                        FilterChip(selected = subjectId == s.id, onClick = { subjectId = s.id }, label = { Text(s.name) })
                    }
                }
                OutlinedTextField(
                    value = startTimeText,
                    onValueChange = { startTimeText = it },
                    label = { Text("Início opcional (HH:MM)") },
                    placeholder = { Text("Ex.: 08:30") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = minutesText,
                    onValueChange = { minutesText = it.filter(Char::isDigit) },
                    label = { Text("Duração em minutos (5–600)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (overlaps) {
                    Text(
                        "Aviso: este horário se sobrepõe a outro bloco no mesmo dia.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val m = minutesText.toIntOrNull()
                    if (m == null || m !in 5..600) {
                        error = "Informe entre 5 e 600 minutos."
                        return@TextButton
                    }
                    if (startTimeText.isNotBlank() && parsedStart == null) {
                        error = "Horário inválido. Use o formato HH:MM."
                        return@TextButton
                    }
                    onSave(initial.copy(dayOfWeek = day, subjectId = subjectId, targetMinutes = m, startTimeMinutes = parsedStart))
                },
            ) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
internal fun DuplicatePlanDialog(
    title: String,
    suggestedName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(suggestedName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Nome da cópia") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name) },
                enabled = name.isNotBlank(),
            ) { Text("Duplicar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
