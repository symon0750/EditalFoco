package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.net.VpnService
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.BlockTargetType
import com.example.domain.BlockerPermissionStatus
import com.example.ui.components.QuietCard
import com.example.ui.components.StatusBadge
import com.example.ui.screens.blocker.AppPickerDialog
import com.example.ui.screens.blocker.BlockedAppsTab
import com.example.ui.screens.blocker.BlockedSitesTab
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.viewmodel.MainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FocusBlockerScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val status by viewModel.blockerStatus.collectAsStateWithLifecycle()
    val rules by viewModel.blockRules.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val installedAppsState by viewModel.installedAppsState.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    var showAppPicker by remember { mutableStateOf(false) }

    val vpnLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.refreshBlockerStatus()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshBlockerStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val appRules = remember(rules) { rules.filter { it.targetType == BlockTargetType.APP_PACKAGE } }
    val siteRules = remember(rules) { rules.filter { it.targetType == BlockTargetType.WEBSITE_DOMAIN } }

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TopAppBar(
            title = { Text("Bloqueador local") },
            navigationIcon = {
                IconButton(onClick = onBack, modifier = Modifier.testTag("blocker_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Voltar")
                }
            },
            actions = {
                IconButton(onClick = { viewModel.refreshBlockerStatus() }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Atualizar diagnóstico")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
        ) {
            PrimaryTabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.background,
            ) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Status") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Apps (${appRules.size})") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Sites (${siteRules.size})") })
            }

            when (selectedTab) {
                0 -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        BlockerStatusOverview(
                            status = status,
                            autoEnableBlockerOnFocus = settings.autoEnableBlockerOnFocus,
                            onToggleAutoEnable = { viewModel.updateAutoEnableBlocker(it) },
                        )
                    }

                    item { Text("As 4 camadas de proteção", style = MaterialTheme.typography.titleMedium) }

                    item {
                        DiagnosticLayerCard(
                            layer = "1. Detecção de aplicativos",
                            description = "Usa UsageStatsManager para identificar apps bloqueados em primeiro plano.",
                            isReady = status.hasUsageStatsAccess,
                            actionLabel = "Autorizar acesso",
                            onAction = {
                                runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                            },
                        )
                    }

                    item {
                        DiagnosticLayerCard(
                            layer = "2. Aviso imediato",
                            description = "Envia notificação discreta convidando você a retornar ao estudo.",
                            isReady = status.hasPostNotifications,
                            actionLabel = "Abrir notificações",
                            onAction = {
                                runCatching {
                                    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                    }
                                    context.startActivity(intent)
                                }
                            },
                        )
                    }

                    item {
                        QuietCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("3. Redirecionamento ativo (opcional)", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "Abre a tela de foco sobre o app bloqueado (exige \"Sobreposição\"). Sem isso, funciona em Modo Aviso.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = settings.redirectModeEnabled,
                                    onCheckedChange = { viewModel.setRedirectModeEnabled(it) },
                                )
                            }
                            if (!status.hasOverlayPermission) {
                                Spacer(Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = {
                                        val intent = Intent(
                                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                            Uri.parse("package:${context.packageName}"),
                                        )
                                        runCatching { context.startActivity(intent) }
                                    },
                                    modifier = Modifier.height(48.dp),
                                ) {
                                    Text("Conceder sobreposição")
                                }
                            }
                        }
                    }

                    item {
                        DiagnosticLayerCard(
                            layer = "4. Bloqueio efetivo de sites (DNS local)",
                            description = "VPN local apenas para DNS (UDP/53): bloqueia domínios da sua lista com NXDOMAIN e encaminha consultas permitidas ao DNS da rede atual.",
                            isReady = status.hasVpnPermission && !status.otherVpnActive,
                            readyLabel = "VPN pronta",
                            pendingLabel = if (status.otherVpnActive) "Conflito VPN" else "Pendente",
                            actionLabel = "Autorizar VPN local",
                            onAction = {
                                val prep = VpnService.prepare(context)
                                if (prep != null) vpnLauncher.launch(prep)
                                else viewModel.refreshBlockerStatus()
                            },
                        )
                    }

                    item {
                        QuietCard {
                            Text("Transparência e limitações", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "• Os dados de estudo são 100% locais; o bloqueador DNS usa rede apenas para resolver domínios permitidos.\n" +
                                    "• O EditalFoco não usa API de Acessibilidade nem permissões invasivas.\n" +
                                    "• O Android permite apenas uma VPN ativa por vez.\n" +
                                    "• Navegadores com DoH (DNS criptografado próprio) podem ignorar o DNS local.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                1 -> BlockedAppsTab(
                    appRules = appRules,
                    onPickApp = {
                        viewModel.ensureInstalledAppsLoaded()
                        showAppPicker = true
                    },
                    onToggleRule = { id, enabled -> viewModel.toggleBlockRule(id, enabled) },
                    onDeleteRule = { id -> viewModel.deleteBlockRule(id) },
                )

                2 -> BlockedSitesTab(
                    siteRules = siteRules,
                    onAddDomain = { domain ->
                        viewModel.addBlockRule(BlockTargetType.WEBSITE_DOMAIN, domain, domain)
                    },
                    onToggleRule = { id, enabled -> viewModel.toggleBlockRule(id, enabled) },
                    onDeleteRule = { id -> viewModel.deleteBlockRule(id) },
                )
            }
        }
    }

    if (showAppPicker) {
        AppPickerDialog(
            installedApps = installedAppsState.apps,
            isLoading = installedAppsState.isLoading,
            onRefresh = { viewModel.refreshInstalledApps() },
            onSelectApp = { app ->
                viewModel.addBlockRule(BlockTargetType.APP_PACKAGE, app.packageName, app.appLabel)
                showAppPicker = false
            },
            onDismiss = { showAppPicker = false },
        )
    }
}

@Composable
internal fun BlockerStatusOverview(
    status: BlockerPermissionStatus,
    autoEnableBlockerOnFocus: Boolean,
    onToggleAutoEnable: (Boolean) -> Unit,
) {
    val sem = LocalSemanticColors.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        QuietCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column {
                    Text(
                        text = "Modo atual: ${status.enforcementMode.label}",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.testTag("blocker_enforcement_mode_label"),
                    )
                    Text(
                        "100% local no aparelho, ativado somente durante o foco.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Ativar ao iniciar foco", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Liga monitoramento automaticamente ao começar um Pomodoro",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = autoEnableBlockerOnFocus,
                    onCheckedChange = onToggleAutoEnable,
                )
            }
            if (status.activeDnsServers.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        Icons.Rounded.Dns,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "DNS do sistema: ${status.activeDnsServers.joinToString(", ")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("blocker_active_dns_servers"),
                    )
                }
            }
        }
        if (status.otherVpnActive) {
            DiagnosticWarningCard(
                title = "Outra VPN detectada",
                body = "O Android permite apenas uma VPN ativa por vez. Desative a outra VPN para usar o bloqueio local de sites por DNS.",
                containerColor = sem.warningContainer,
                iconTint = sem.warning,
                tag = "blocker_other_vpn_warning",
            )
        }
        if (status.hasPrivateDnsConflict) {
            DiagnosticWarningCard(
                title = "DNS Privado detectado",
                body = "O DNS Privado do Android ou DNS-over-HTTPS (DoH) no navegador pode contornar o bloqueio local de sites.",
                containerColor = sem.warningContainer,
                iconTint = sem.warning,
                tag = "blocker_private_dns_warning",
            )
        }
    }
}

@Composable
private fun DiagnosticWarningCard(
    title: String,
    body: String,
    containerColor: androidx.compose.ui.graphics.Color,
    iconTint: androidx.compose.ui.graphics.Color,
    tag: String,
) {
    Surface(
        color = containerColor,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = iconTint)
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(body, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun DiagnosticLayerCard(
    layer: String,
    description: String,
    isReady: Boolean,
    readyLabel: String = "Pronto",
    pendingLabel: String = "Pendente",
    actionLabel: String,
    onAction: () -> Unit,
) {
    QuietCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(layer, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            StatusBadge(
                text = if (isReady) readyLabel else pendingLabel,
                containerColor = if (isReady) MaterialTheme.colorScheme.tertiaryContainer
                else MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = if (isReady) MaterialTheme.colorScheme.onTertiaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!isReady) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onAction, modifier = Modifier.height(48.dp)) {
                Text(actionLabel)
            }
        } else {
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(
                    Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(16.dp),
                )
                Text("Permissão ativa", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
            }
        }
    }
}
