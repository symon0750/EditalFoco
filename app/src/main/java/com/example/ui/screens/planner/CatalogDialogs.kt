package com.example.ui.screens.planner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.Subject
import com.example.domain.Topic
import com.example.ui.components.SubjectColorGridDialog
import com.example.ui.components.SubjectColorSwatchButton

@Composable
fun SubjectFormDialog(
    initial: Subject,
    onSave: (Subject) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember(initial) { mutableStateOf(initial.name) }
    var colorToken by remember(initial) { mutableStateOf(initial.colorToken) }
    var showColorPicker by remember { mutableStateOf(false) }

    if (showColorPicker) {
        SubjectColorGridDialog(
            currentToken = colorToken,
            onSelectToken = { selected ->
                colorToken = selected
                showColorPicker = false
            },
            onDismiss = { showColorPicker = false },
        )
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(if (initial.id == 0L) "Nova disciplina" else "Editar disciplina") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Nome da disciplina") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("subject_name_input"),
                    )
                    SubjectColorSwatchButton(
                        colorToken = colorToken,
                        onClick = { showColorPicker = true },
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { onSave(initial.copy(name = name, colorToken = colorToken)) },
                    enabled = name.isNotBlank(),
                    modifier = Modifier.testTag("subject_save_button"),
                ) { Text("Salvar") }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
        )
    }
}

@Composable
internal fun TopicFormDialog(
    initial: Topic,
    onSave: (Topic) -> Unit,
    onDismiss: () -> Unit,
) {
    var title by remember(initial) { mutableStateOf(initial.title) }
    var notes by remember(initial) { mutableStateOf(initial.notes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == 0L) "Novo assunto" else "Editar assunto") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Título do assunto") },
                    placeholder = { Text("Ex.: Princípios Constitucionais") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("topic_title_input"),
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notas (opcional)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(initial.copy(title = title, notes = notes)) },
                enabled = title.isNotBlank(),
                modifier = Modifier.testTag("topic_save_button"),
            ) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
