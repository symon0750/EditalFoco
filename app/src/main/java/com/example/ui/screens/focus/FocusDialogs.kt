package com.example.ui.screens.focus

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.DateUtils
import com.example.domain.PomodoroConfig
import com.example.domain.SessionMode

@Composable
fun ConfirmModeSwitchDialog(
    currentMode: SessionMode,
    targetMode: SessionMode,
    elapsedFocusedSeconds: Int,
    interruptedMinSeconds: Int,
    onContinueCurrent: () -> Unit,
    onConfirmSwitch: () -> Unit,
) {
    val isFocus = currentMode == SessionMode.FOCUS
    val willSaveAsInterrupted = isFocus && elapsedFocusedSeconds >= interruptedMinSeconds
    val message = if (isFocus) {
        if (willSaveAsInterrupted) {
            "Você já estudou ${DateUtils.formatDurationHuman(elapsedFocusedSeconds)} nesta sessão de Foco. " +
                "Ao trocar para ${targetMode.label}, o tempo será salvo como interrompido (sem contar Pomodoro e sem concluir revisão vinculada)."
        } else {
            "O tempo decorrido (${DateUtils.formatDurationHuman(elapsedFocusedSeconds)}) ainda não atingiu o limiar de ${interruptedMinSeconds}s. " +
                "Ao trocar para ${targetMode.label}, esta sessão será descartada."
        }
    } else {
        "A ${currentMode.label.lowercase()} atual será encerrada e substituída por ${targetMode.label}, sem gerar registro de estudo."
    }

    AlertDialog(
        onDismissRequest = onContinueCurrent,
        title = { Text("Trocar para ${targetMode.label}?") },
        text = { Text(message) },
        confirmButton = {
            Button(
                onClick = onConfirmSwitch,
                modifier = Modifier.testTag("confirm_mode_switch_button"),
            ) {
                Text("Confirmar troca")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onContinueCurrent,
                modifier = Modifier.testTag("cancel_mode_switch_button"),
            ) {
                Text("Continuar")
            }
        },
    )
}

@Composable
fun ConfirmStopDialog(
    elapsedFocusedSeconds: Int,
    interruptedMinSeconds: Int,
    onContinue: () -> Unit,
    onConfirmStop: () -> Unit,
) {
    val willSave = elapsedFocusedSeconds >= interruptedMinSeconds
    AlertDialog(
        onDismissRequest = onContinue,
        title = { Text("Encerrar sessão de Foco?") },
        text = {
            Text(
                if (willSave) {
                    "O tempo focado (${DateUtils.formatDurationHuman(elapsedFocusedSeconds)}) será salvo como interrompido " +
                        "e somado ao ciclo (sem contar como Pomodoro concluído)."
                } else {
                    "O tempo focado (${DateUtils.formatDurationHuman(elapsedFocusedSeconds)}) está abaixo do limiar de ${interruptedMinSeconds}s e será descartado."
                },
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmStop,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.testTag("confirm_stop_button"),
            ) {
                Text(if (willSave) "Encerrar e salvar" else "Descartar e encerrar")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onContinue,
                modifier = Modifier.testTag("cancel_stop_button"),
            ) {
                Text("Continuar focando")
            }
        },
    )
}

@Composable
fun ConfirmSkipFocusDialog(
    elapsedFocusedSeconds: Int,
    interruptedMinSeconds: Int,
    onContinue: () -> Unit,
    onConfirmSkip: () -> Unit,
) {
    val willSave = elapsedFocusedSeconds >= interruptedMinSeconds
    AlertDialog(
        onDismissRequest = onContinue,
        title = { Text("Pular etapa de Foco?") },
        text = {
            Text(
                if (willSave) {
                    "Você focou por ${DateUtils.formatDurationHuman(elapsedFocusedSeconds)}. " +
                        "Ao pular para a próxima etapa, este tempo será salvo como interrompido (sem contar Pomodoro nem concluir revisão)."
                } else {
                    "O tempo decorrido (${DateUtils.formatDurationHuman(elapsedFocusedSeconds)}) não atingiu o limiar de ${interruptedMinSeconds}s. " +
                        "Ao pular para a próxima etapa, esta sessão será descartada."
                },
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmSkip,
                modifier = Modifier.testTag("confirm_skip_focus_button"),
            ) {
                Text("Confirmar e pular")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onContinue,
                modifier = Modifier.testTag("cancel_skip_focus_button"),
            ) {
                Text("Continuar no Foco")
            }
        },
    )
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimerSettingsSheet(
    config: PomodoroConfig,
    onSave: (PomodoroConfig) -> Unit,
    onRestoreDefaults: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var focusText by remember(config) { mutableStateOf(config.focusMinutes.toString()) }
    var shortText by remember(config) { mutableStateOf(config.shortBreakMinutes.toString()) }
    var longText by remember(config) { mutableStateOf(config.longBreakMinutes.toString()) }
    var cyclesText by remember(config) { mutableStateOf(config.cyclesBeforeLongBreak.toString()) }
    var goalText by remember(config) { mutableStateOf(config.dailyGoalPomodoros.toString()) }
    var thresholdText by remember(config) { mutableStateOf(config.interruptedMinSeconds.toString()) }
    var soundEnabled by remember(config) { mutableStateOf(config.soundEnabled) }
    var vibrationEnabled by remember(config) { mutableStateOf(config.vibrationEnabled) }
    var autoStartBreak by remember(config) { mutableStateOf(config.autoStartBreak) }
    var keepScreenOn by remember(config) { mutableStateOf(config.keepScreenOn) }
    var keepBlockerOnBreak by remember(config) { mutableStateOf(config.keepBlockerOnBreak) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var showRestoreConfirm by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Configurações do temporizador",
                    style = MaterialTheme.typography.headlineSmall,
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Fechar")
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = focusText,
                    onValueChange = { focusText = it.filter(Char::isDigit) },
                    label = { Text("Foco (min)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("timer_cfg_focus"),
                )
                OutlinedTextField(
                    value = shortText,
                    onValueChange = { shortText = it.filter(Char::isDigit) },
                    label = { Text("Pausa curta") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("timer_cfg_short"),
                )
                OutlinedTextField(
                    value = longText,
                    onValueChange = { longText = it.filter(Char::isDigit) },
                    label = { Text("Pausa longa") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("timer_cfg_long"),
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = cyclesText,
                    onValueChange = { cyclesText = it.filter(Char::isDigit) },
                    label = { Text("Ciclos p/ longa") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = goalText,
                    onValueChange = { goalText = it.filter(Char::isDigit) },
                    label = { Text("Meta diária") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

            OutlinedTextField(
                value = thresholdText,
                onValueChange = { thresholdText = it.filter(Char::isDigit) },
                label = { Text("Limiar p/ salvar interrompida (s)") },
                supportingText = { Text("Entre 10 e 300 segundos") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            SettingsToggleRow(
                title = "Som ao concluir",
                subtitle = "Reproduz o toque de notificação ao terminar o ciclo",
                checked = soundEnabled,
                testTag = "timer_cfg_sound_switch",
                onCheckedChange = { soundEnabled = it },
            )
            SettingsToggleRow(
                title = "Vibração ao concluir",
                subtitle = "Emite alerta tátil quando o tempo chega a zero",
                checked = vibrationEnabled,
                testTag = "timer_cfg_vibration_switch",
                onCheckedChange = { vibrationEnabled = it },
            )
            SettingsToggleRow(
                title = "Manter tela ligada durante o foco",
                subtitle = "Impede o bloqueio automático enquanto o timer roda",
                checked = keepScreenOn,
                testTag = "timer_cfg_keep_screen_switch",
                onCheckedChange = { keepScreenOn = it },
            )
            SettingsToggleRow(
                title = "Iniciar pausa automaticamente",
                subtitle = "Começa a pausa logo após salvar o Foco",
                checked = autoStartBreak,
                testTag = "timer_cfg_auto_break_switch",
                onCheckedChange = { autoStartBreak = it },
            )
            SettingsToggleRow(
                title = "Manter bloqueador nas pausas",
                subtitle = "Evita distrações mesmo durante a pausa automática",
                checked = keepBlockerOnBreak,
                testTag = "timer_cfg_blocker_break_switch",
                onCheckedChange = { keepBlockerOnBreak = it },
            )

            validationError?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Spacer(Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = { showRestoreConfirm = true },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("timer_cfg_restore_button"),
                ) {
                    Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Padrão")
                }
                Button(
                    onClick = {
                        val f = focusText.toIntOrNull()
                        val s = shortText.toIntOrNull()
                        val l = longText.toIntOrNull()
                        val c = cyclesText.toIntOrNull()
                        val g = goalText.toIntOrNull()
                        val t = thresholdText.toIntOrNull()
                        if (f == null || f !in 1..240 || s == null || s !in 1..60 ||
                            l == null || l !in 1..120 || c == null || c !in 1..12 ||
                            g == null || g !in 1..50 || t == null || t !in 10..300
                        ) {
                            validationError = "Verifique os limites: foco 1–240, curta 1–60, longa 1–120, ciclos 1–12, meta 1–50, limiar 10–300s."
                            return@Button
                        }
                        onSave(
                            config.copy(
                                focusMinutes = f,
                                shortBreakMinutes = s,
                                longBreakMinutes = l,
                                cyclesBeforeLongBreak = c,
                                dailyGoalPomodoros = g,
                                interruptedMinSeconds = t,
                                soundEnabled = soundEnabled,
                                vibrationEnabled = vibrationEnabled,
                                autoStartBreak = autoStartBreak,
                                keepScreenOn = keepScreenOn,
                                keepBlockerOnBreak = keepBlockerOnBreak,
                            ),
                        )
                        onDismiss()
                    },
                    modifier = Modifier
                        .weight(1.3f)
                        .height(48.dp)
                        .testTag("timer_cfg_save_button"),
                ) {
                    Text("Salvar")
                }
            }
        }
    }

    if (showRestoreConfirm) {
        ConfirmRestoreDefaultsDialog(
            onConfirm = {
                onRestoreDefaults()
                showRestoreConfirm = false
                onDismiss()
            },
            onDismiss = { showRestoreConfirm = false },
        )
    }
}

@Composable
fun ConfirmRestoreDefaultsDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Restaurar padrões sugeridos?") },
        text = {
            Text(
                "Os tempos voltarão para 25 min de foco, 5 min de pausa curta, 15 min de pausa longa, " +
                    "4 ciclos e meta de 8 pomodoros, com som e vibração ativos e tela/bloqueador na pausa desativados.",
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                modifier = Modifier.testTag("confirm_restore_defaults_button"),
            ) {
                Text("Restaurar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        },
    )
}
