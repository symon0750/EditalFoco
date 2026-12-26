package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.ActivityType
import com.example.domain.ThemeMode
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.QuietCard
import com.example.ui.components.SectionHeader
import com.example.ui.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    onOpenBlocker: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val activities by viewModel.activityTypes.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var newActivityName by remember { mutableStateOf("") }
    var renamingActivity by remember { mutableStateOf<ActivityType?>(null) }
    var deletingActivity by remember { mutableStateOf<ActivityType?>(null) }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        viewModel.exportBackupToStream(stream)
                    } ?: error("Não foi possível abrir o destino selecionado.")
                }
            }.onSuccess {
                viewModel.notifyMessage("Backup JSON exportado com sucesso.")
            }.onFailure { err ->
                viewModel.notifyMessage(err.message ?: "Não foi possível exportar o backup.")
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        viewModel.importBackupFromStream {
            context.contentResolver.openInputStream(uri)
                ?: error("Não foi possível ler o arquivo selecionado.")
        }
    }

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Text(
                    text = "Configurações",
                    style = MaterialTheme.typography.headlineLarge,
                )
            }

            item {
                SectionHeader(title = "Aparência")
                QuietCard {
                    Text("Tema", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { viewModel.updateThemeMode(mode) },
                                label = { Text(mode.label) },
                                modifier = Modifier.testTag("theme_chip_${mode.name.lowercase()}"),
                            )
                        }
                    }
                }
            }

            item {
                SectionHeader(title = "Bloqueador")
                QuietCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Ativar automaticamente no Foco", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Liga a proteção local ao iniciar uma sessão de foco",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = settings.autoEnableBlockerOnFocus,
                            onCheckedChange = { viewModel.updateAutoEnableBlocker(it) },
                            modifier = Modifier.testTag("settings_auto_blocker_switch"),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                QuietCard(
                    onClick = onOpenBlocker,
                    modifier = Modifier.testTag("settings_open_blocker_card"),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Column {
                                Text("Bloqueador local", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Gerencie apps, sites e permissões de proteção",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item {
                SectionHeader(title = "Backup local")
                QuietCard {
                    Text(
                        "Exporte ou restaure seus dados e preferências em arquivo .json no próprio dispositivo, sem conta ou nuvem.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FilledTonalButton(
                            onClick = {
                                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                exportBackupLauncher.launch("editalfoco_backup_$stamp.json")
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("settings_export_backup_button"),
                        ) {
                            Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Exportar")
                        }
                        OutlinedButton(
                            onClick = {
                                importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("settings_import_backup_button"),
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Restaurar")
                        }
                    }
                }
            }

            item {
                SectionHeader(title = "Tipos de atividade")
                Text(
                    "Crie, renomeie, desative ou exclua tipos sem histórico vinculado. O histórico é preservado ao renomear.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = newActivityName,
                        onValueChange = { newActivityName = it },
                        label = { Text("Nova atividade (ex.: Simulado)") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_new_activity_input"),
                    )
                    FilledTonalButton(
                        onClick = {
                            viewModel.saveActivityType(ActivityType(name = newActivityName))
                            newActivityName = ""
                        },
                        enabled = newActivityName.isNotBlank(),
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("settings_add_activity_button"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Adicionar atividade")
                    }
                }
            }

            items(activities, key = { it.id }) { act ->
                QuietCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(act.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (act.isActive) "Disponível nas sessões" else "Oculta em novas sessões",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = { renamingActivity = act },
                            modifier = Modifier.testTag("rename_activity_${act.id}"),
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Renomear atividade")
                        }
                        IconButton(
                            onClick = { deletingActivity = act },
                            modifier = Modifier.testTag("delete_activity_${act.id}"),
                        ) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Excluir atividade",
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                        Switch(
                            checked = act.isActive,
                            onCheckedChange = { viewModel.setActivityTypeActive(act.id, it) },
                            modifier = Modifier.testTag("toggle_activity_${act.id}"),
                        )
                    }
                }
            }
        }
    }

    renamingActivity?.let { act ->
        RenameActivityDialog(
            activity = act,
            onSave = { newName ->
                viewModel.renameActivityType(act.id, newName)
                renamingActivity = null
            },
            onDismiss = { renamingActivity = null },
        )
    }

    deletingActivity?.let { act ->
        ConfirmDeleteDialog(
            title = "Excluir tipo de atividade?",
            message = "Apenas tipos sem sessões vinculadas (e que não sejam o último tipo ativo) podem ser excluídos.",
            onConfirm = {
                viewModel.deleteActivityType(act.id)
                deletingActivity = null
            },
            onDismiss = { deletingActivity = null },
        )
    }
}

@Composable
private fun RenameActivityDialog(
    activity: ActivityType,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember(activity.id) { mutableStateOf(activity.name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Renomear atividade") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nome da atividade") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "As sessões antigas serão atualizadas automaticamente com o novo nome.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(name) },
                enabled = name.isNotBlank(),
            ) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
