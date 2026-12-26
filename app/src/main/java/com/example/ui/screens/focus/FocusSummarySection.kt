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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.domain.PomodoroState
import com.example.ui.components.QuietCard

private const val MIN_DAILY_GOAL = 1
private const val MAX_DAILY_GOAL = 50

@Composable
fun FocusTodaySummarySection(
    state: PomodoroState,
    pendingReviewsCount: Int,
    onEditDailyGoal: () -> Unit,
    onOpenStudies: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val goalProgress = (state.todayCompletedPomodoros.toFloat() /
        state.dailyGoalPomodoros.coerceAtLeast(MIN_DAILY_GOAL).toFloat()).coerceIn(0f, 1f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        QuietCard(
            onClick = onEditDailyGoal,
            modifier = Modifier.testTag("focus_daily_goal_card"),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Meta diária", style = MaterialTheme.typography.titleSmall)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        "${state.todayCompletedPomodoros}/${state.dailyGoalPomodoros} pomodoros",
                        style = MaterialTheme.typography.labelLarge,
                        color = cs.primary,
                        modifier = Modifier.testTag("focus_daily_goal_label"),
                    )
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Editar meta diária",
                        tint = cs.primary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { goalProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape),
                color = cs.primary,
                trackColor = cs.surfaceContainerHighest,
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (pendingReviewsCount > 0) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = cs.tertiary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "$pendingReviewsCount revisão(ões) para hoje",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                        )
                    }
                } else {
                    Text(
                        text = "Toque para ajustar a meta",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                }
                TextButton(
                    onClick = onOpenStudies,
                    modifier = Modifier.testTag("focus_open_studies_button"),
                ) {
                    Text("Estudos")
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
fun DailyGoalDialog(
    currentGoal: Int,
    completedToday: Int,
    onSave: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var goalText by remember(currentGoal) { mutableStateOf(currentGoal.toString()) }
    var validationError by remember { mutableStateOf<String?>(null) }
    val parsedGoal = goalText.toIntOrNull()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Meta diária de pomodoros") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            val next = ((parsedGoal ?: currentGoal) - 1).coerceIn(MIN_DAILY_GOAL, MAX_DAILY_GOAL)
                            goalText = next.toString()
                            validationError = null
                        },
                        enabled = parsedGoal == null || parsedGoal > MIN_DAILY_GOAL,
                        modifier = Modifier.testTag("daily_goal_decrement_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Remove,
                            contentDescription = "Diminuir meta diária",
                        )
                    }
                    OutlinedTextField(
                        value = goalText,
                        onValueChange = { input ->
                            goalText = input.filter(Char::isDigit).take(3)
                            validationError = null
                        },
                        singleLine = true,
                        isError = validationError != null,
                        textStyle = MaterialTheme.typography.titleLarge.copy(
                            textAlign = TextAlign.Center,
                        ),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .width(96.dp)
                            .testTag("daily_goal_input"),
                    )
                    FilledTonalIconButton(
                        onClick = {
                            val next = ((parsedGoal ?: currentGoal) + 1).coerceIn(MIN_DAILY_GOAL, MAX_DAILY_GOAL)
                            goalText = next.toString()
                            validationError = null
                        },
                        enabled = parsedGoal == null || parsedGoal < MAX_DAILY_GOAL,
                        modifier = Modifier.testTag("daily_goal_increment_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Aumentar meta diária",
                        )
                    }
                }
                Text(
                    text = validationError
                        ?: "Hoje: $completedToday concluído(s) · Limite: $MIN_DAILY_GOAL a $MAX_DAILY_GOAL pomodoros",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (validationError != null) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.testTag("daily_goal_helper_text"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val value = goalText.toIntOrNull()
                    if (value == null || value !in MIN_DAILY_GOAL..MAX_DAILY_GOAL) {
                        validationError = "Informe um valor entre $MIN_DAILY_GOAL e $MAX_DAILY_GOAL pomodoros."
                        return@Button
                    }
                    onSave(value)
                    onDismiss()
                },
                modifier = Modifier.testTag("daily_goal_save_button"),
            ) {
                Text("Salvar")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("daily_goal_cancel_button"),
            ) {
                Text("Cancelar")
            }
        },
    )
}
