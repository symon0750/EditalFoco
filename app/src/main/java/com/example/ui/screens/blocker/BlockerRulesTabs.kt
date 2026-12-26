package com.example.ui.screens.blocker

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.BlockRule
import com.example.domain.BlockTargetType
import com.example.domain.InstalledAppInfo
import com.example.ui.components.EmptyStateView
import com.example.ui.components.QuietCard

@Composable
internal fun BlockedAppsTab(
    appRules: List<BlockRule>,
    onPickApp: () -> Unit,
    onToggleRule: (Long, Boolean) -> Unit,
    onDeleteRule: (Long) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Aplicativos bloqueados", style = MaterialTheme.typography.titleMedium)
                FilledTonalButton(
                    onClick = onPickApp,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("add_blocked_app_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Escolher app")
                }
            }
        }

        if (appRules.isEmpty()) {
            item {
                EmptyStateView(
                    icon = Icons.Rounded.Apps,
                    title = "Nenhum aplicativo na lista",
                    subtitle = "Selecione aplicativos distrativos instalados no aparelho.",
                )
            }
        } else {
            items(appRules, key = { it.id }) { rule ->
                QuietCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(rule.displayLabel, style = MaterialTheme.typography.titleMedium)
                            Text(
                                rule.identifier,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Switch(
                                checked = rule.isEnabled,
                                onCheckedChange = { onToggleRule(rule.id, it) },
                            )
                            IconButton(onClick = { onDeleteRule(rule.id) }) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Remover regra de app",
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

@Composable
internal fun BlockedSitesTab(
    siteRules: List<BlockRule>,
    onAddDomain: (String) -> Unit,
    onToggleRule: (Long, Boolean) -> Unit,
    onDeleteRule: (Long) -> Unit,
) {
    var newDomain by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = newDomain,
                    onValueChange = { newDomain = it },
                    label = { Text("Domínio (ex.: instagram.com)") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("blocked_domain_input"),
                )
                FilledTonalButton(
                    onClick = {
                        onAddDomain(newDomain)
                        newDomain = ""
                    },
                    enabled = newDomain.isNotBlank(),
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("add_blocked_domain_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Adicionar site")
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "URLs completas são normalizadas automaticamente (ex.: https://www.site.com/path → site.com) e bloqueiam subdomínios.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (siteRules.isEmpty()) {
            item {
                EmptyStateView(
                    icon = Icons.Rounded.Language,
                    title = "Nenhum site na lista",
                    subtitle = "Adicione domínios que costumam tirar sua concentração.",
                )
            }
        } else {
            items(siteRules, key = { it.id }) { rule ->
                QuietCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            rule.identifier,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Switch(
                                checked = rule.isEnabled,
                                onCheckedChange = { onToggleRule(rule.id, it) },
                            )
                            IconButton(onClick = { onDeleteRule(rule.id) }) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Remover site bloqueado",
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

@Composable
internal fun AppPickerDialog(
    installedApps: List<InstalledAppInfo>,
    isLoading: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    onSelectApp: (InstalledAppInfo) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Selecionar aplicativo") },
        text = {
            AppPickerContent(
                installedApps = installedApps,
                isLoading = isLoading,
                onSelectApp = onSelectApp,
            )
        },
        dismissButton = if (onRefresh != null) {
            {
                TextButton(
                    onClick = onRefresh,
                    enabled = !isLoading,
                    modifier = Modifier.testTag("app_picker_refresh_button"),
                ) {
                    Text("Atualizar")
                }
            }
        } else null,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fechar") } },
    )
}

@Composable
internal fun AppPickerContent(
    installedApps: List<InstalledAppInfo>,
    isLoading: Boolean,
    onSelectApp: (InstalledAppInfo) -> Unit,
) {
    var filter by remember { mutableStateOf("") }
    val filtered = remember(installedApps, filter) {
        val q = filter.trim().lowercase()
        if (q.isEmpty()) installedApps else installedApps.filter {
            it.appLabel.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = filter,
            onValueChange = { filter = it },
            label = { Text("Buscar app") },
            singleLine = true,
            enabled = !isLoading,
            modifier = Modifier.fillMaxWidth().testTag("app_picker_search_input"),
        )
        when {
            isLoading -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .testTag("app_picker_loading"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "Carregando aplicativos...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            installedApps.isEmpty() -> {
                Text(
                    "Nenhum aplicativo encontrado.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("app_picker_empty"),
                )
            }
            filtered.isEmpty() -> {
                Text(
                    "Nenhum aplicativo encontrado para esta busca.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("app_picker_search_empty"),
                )
            }
            else -> {
                LazyColumn(modifier = Modifier.height(280.dp).testTag("app_picker_list")) {
                    items(filtered, key = { it.packageName }) { app ->
                        TextButton(
                            onClick = { onSelectApp(app) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(app.appLabel, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    app.packageName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
