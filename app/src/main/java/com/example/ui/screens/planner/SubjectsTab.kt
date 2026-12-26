package com.example.ui.screens.planner

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.Subject
import com.example.domain.Topic
import com.example.domain.TopicStatus
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.QuietCard
import com.example.ui.components.SimpleReviewSheet
import com.example.ui.components.SubjectColorDot
import com.example.ui.viewmodel.MainViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SubjectsSectionContent(
    subjects: List<Subject>,
    viewModel: MainViewModel,
) {
    val allTopics by viewModel.allTopics.collectAsStateWithLifecycle()
    val reviewMigrationState by viewModel.reviewMigrationState.collectAsStateWithLifecycle()

    var expandedSubjectIds by remember { mutableStateOf(setOf<Long>()) }
    var editingSubject by remember { mutableStateOf<Subject?>(null) }
    var deletingSubject by remember { mutableStateOf<Subject?>(null) }
    var inUseSubject by remember { mutableStateOf<Pair<Subject, String>?>(null) }
    var editingTopic by remember { mutableStateOf<Topic?>(null) }
    var deletingTopic by remember { mutableStateOf<Topic?>(null) }
    var reviewTopic by remember { mutableStateOf<Topic?>(null) }

    val topicsBySubject = remember(allTopics) { allTopics.groupBy { it.subjectId } }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            FilledTonalButton(
                onClick = { editingSubject = Subject(name = "") },
                modifier = Modifier
                    .height(48.dp)
                    .testTag("add_subject_button"),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Disciplina")
            }
        }

        if (subjects.isEmpty()) {
            EmptyStateView(
                icon = Icons.Rounded.MenuBook,
                title = "Nenhuma disciplina cadastrada",
                subtitle = "Adicione suas disciplinas para gerenciar assuntos, ciclos, agendas e revisões.",
            )
        } else {
            subjects.forEach { subject ->
                val isExpanded = subject.id in expandedSubjectIds
                val subjectTopics = topicsBySubject[subject.id].orEmpty()

                QuietCard(
                    onClick = {
                        expandedSubjectIds = if (isExpanded) {
                            expandedSubjectIds - subject.id
                        } else {
                            expandedSubjectIds + subject.id
                        }
                    },
                    modifier = Modifier.testTag("subject_card_${subject.id}"),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        SubjectColorDot(
                            token = subject.colorToken,
                            size = 12.dp,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(subject.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${subject.studiedTopicCount}/${subject.topicCount} assuntos",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { editingSubject = subject }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Editar disciplina")
                        }
                        IconButton(onClick = { deletingSubject = subject }) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Excluir disciplina",
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                        Icon(
                            imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (isExpanded) "Recolher assuntos" else "Expandir assuntos",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    AnimatedVisibility(visible = isExpanded) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            HorizontalDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Assuntos", style = MaterialTheme.typography.labelLarge)
                                TextButton(
                                    onClick = { editingTopic = Topic(subjectId = subject.id, title = "") },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("add_topic_button_${subject.id}"),
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Assunto")
                                }
                            }

                            if (subjectTopics.isEmpty()) {
                                Text(
                                    "Nenhum assunto cadastrado nesta disciplina.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                subjectTopics.forEach { topic ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = topic.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                modifier = Modifier.weight(1f),
                                            )
                                            IconButton(onClick = { editingTopic = topic }) {
                                                Icon(Icons.Rounded.Edit, contentDescription = "Editar assunto")
                                            }
                                            IconButton(onClick = { deletingTopic = topic }) {
                                                Icon(
                                                    Icons.Rounded.DeleteOutline,
                                                    contentDescription = "Excluir assunto",
                                                    tint = MaterialTheme.colorScheme.error,
                                                )
                                            }
                                        }
                                        if (topic.notes.isNotBlank()) {
                                            Text(
                                                text = topic.notes,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            TopicStatus.entries.forEach { st ->
                                                FilterChip(
                                                    selected = topic.status == st,
                                                    onClick = { viewModel.updateTopicStatus(topic.id, st) },
                                                    label = { Text(st.label) },
                                                )
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = { reviewTopic = topic },
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("topic_schedule_reviews_${topic.id}"),
                                        ) {
                                            Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Agendar revisão")
                                        }
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingSubject?.let { initial ->
        SubjectFormDialog(
            initial = initial,
            onSave = { updated ->
                viewModel.saveSubject(updated)
                editingSubject = null
            },
            onDismiss = { editingSubject = null },
        )
    }

    deletingSubject?.let { sub ->
        ConfirmDeleteDialog(
            title = "Excluir disciplina?",
            message = "Disciplinas usadas em ciclos, agendas ou histórico não podem ser excluídas diretamente; nesse caso você poderá arquivá-la.",
            onConfirm = {
                deletingSubject = null
                viewModel.deleteSubject(
                    id = sub.id,
                    onInUse = { msg -> inUseSubject = sub to msg },
                )
            },
            onDismiss = { deletingSubject = null },
        )
    }

    inUseSubject?.let { (sub, msg) ->
        AlertDialog(
            onDismissRequest = { inUseSubject = null },
            title = { Text("Disciplina em uso") },
            text = { Text(msg) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.archiveSubject(sub.id, true)
                        inUseSubject = null
                    },
                    modifier = Modifier.testTag("confirm_archive_in_use_button"),
                ) {
                    Text("Arquivar disciplina")
                }
            },
            dismissButton = {
                TextButton(onClick = { inUseSubject = null }) { Text("Fechar") }
            },
        )
    }

    editingTopic?.let { initial ->
        TopicFormDialog(
            initial = initial,
            onSave = { updated ->
                viewModel.saveTopic(updated)
                editingTopic = null
            },
            onDismiss = { editingTopic = null },
        )
    }

    deletingTopic?.let { topic ->
        ConfirmDeleteDialog(
            title = "Excluir assunto?",
            message = "O assunto \"${topic.title}\" e suas revisões pendentes serão removidos.",
            onConfirm = {
                viewModel.deleteTopic(topic.id)
                deletingTopic = null
            },
            onDismiss = { deletingTopic = null },
        )
    }

    reviewTopic?.let { topic ->
        SimpleReviewSheet(
            subjects = subjects,
            topics = allTopics,
            observePendingDueDays = viewModel::observePendingDueDaysForTopic,
            migrationState = reviewMigrationState,
            onRetryMigration = { viewModel.retryReviewIntervalsMigration() },
            initialSubjectId = topic.subjectId,
            initialTopicId = topic.id,
            onSaveTopicIntervals = { tId, intervals ->
                viewModel.updateTopicReviewIntervals(tId, intervals)
            },
            onConfirmSave = { tId, drafts ->
                viewModel.saveSelectedReviews(tId, drafts) {
                    reviewTopic = null
                }
            },
            onDismiss = { reviewTopic = null },
        )
    }
}
