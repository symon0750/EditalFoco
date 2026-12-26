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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import com.example.domain.DateUtils
import com.example.domain.StudySession
import com.example.ui.components.StatusBadge

/**
 * Post-session summary sheet for an already-persisted COMPLETED focus session.
 * - Temporary dismissal (X / Back / swipe-down / "Agora não") keeps pending_post_summary = 1.
 * - Explicit "Salvar nota e concluir" or "Dispensar definitivamente" sets pending_post_summary = 0.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostSessionSheet(
    session: StudySession,
    reviewRequested: Boolean,
    onSaveAndComplete: (String) -> Unit,
    onTemporaryClose: () -> Unit,
    onDismissPermanently: () -> Unit,
    onScheduleReviews: ((Long, Long) -> Unit)? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var notes by remember(session.id) { mutableStateOf(session.notes) }

    ModalBottomSheet(
        onDismissRequest = onTemporaryClose,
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                    )
                    Text(
                        text = "Sessão concluída",
                        style = MaterialTheme.typography.headlineSmall,
                    )
                }
                IconButton(
                    onClick = onTemporaryClose,
                    modifier = Modifier.testTag("post_session_temp_close_button"),
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Fechar por agora")
                }
            }

            StatusBadge(
                text = "Salva automaticamente · ${DateUtils.formatDurationHuman(session.durationSeconds)}",
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.testTag("post_session_saved_badge"),
            )

            Text(
                text = listOfNotNull(
                    session.subjectName ?: "Sessão livre",
                    session.topicTitle,
                    session.activityTypeName,
                ).joinToString(" · "),
                style = MaterialTheme.typography.titleMedium,
            )

            Text(
                text = "${DateUtils.formatDateTimeBr(session.startedAtMillis)} · +${session.pomodoroCount} Pomodoro",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Anotação da sessão (opcional)") },
                placeholder = { Text("Pontos-chave, dúvidas ou próximos passos...") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("post_session_notes_input"),
            )

            if (session.topicId != null && onScheduleReviews != null) {
                if (reviewRequested) {
                    FilledTonalButton(
                        onClick = { onScheduleReviews(session.topicId, session.id) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("post_session_schedule_reviews_button"),
                    ) {
                        Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Confirmar datas de revisão")
                    }
                } else {
                    OutlinedButton(
                        onClick = { onScheduleReviews(session.topicId, session.id) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("post_session_schedule_reviews_button"),
                    ) {
                        Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Agendar revisão deste assunto")
                    }
                }
            }

            Button(
                onClick = { onSaveAndComplete(notes) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("post_session_complete_button"),
            ) {
                Text("Salvar nota e concluir")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TextButton(
                    onClick = onTemporaryClose,
                    modifier = Modifier.testTag("post_session_later_button"),
                ) {
                    Text("Agora não")
                }
                TextButton(
                    onClick = onDismissPermanently,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant),
                    modifier = Modifier.testTag("post_session_dismiss_perm_button"),
                ) {
                    Text("Dispensar definitivamente")
                }
            }
        }
    }
}
