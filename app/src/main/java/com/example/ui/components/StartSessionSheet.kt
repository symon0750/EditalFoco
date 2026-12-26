package com.example.ui.components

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.ActivityType
import com.example.domain.CycleItem
import com.example.domain.DateUtils
import com.example.domain.ReviewTask
import com.example.domain.ScheduleBlock
import com.example.domain.SessionContext
import com.example.domain.SessionSourceType
import com.example.domain.Subject
import com.example.domain.Topic

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StartSessionSheet(
    initialContext: SessionContext,
    subjects: List<Subject>,
    topics: List<Topic>,
    activityTypes: List<ActivityType>,
    activeCycleItems: List<CycleItem>,
    todayScheduleBlocks: List<ScheduleBlock>,
    pendingReviewTasks: List<ReviewTask> = emptyList(),
    title: String = "Configurar sessão de foco",
    onApplyContext: (SessionContext) -> Unit,
    onStartFocus: (SessionContext) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isLockedReview = StartSessionContextHelper.isLockedReview(initialContext)
    // Kept un-remembered so midnight rollover refreshes labels on recomposition.
    val todayEpochDay = DateUtils.todayEpochDay()

    var draft by remember(initialContext) {
        mutableStateOf(StartSessionContextHelper.initialDraft(initialContext))
    }

    val activeSubjects = remember(subjects) { subjects.filter { !it.isArchived } }
    val filteredTopics = remember(topics, draft.selectedSubjectId) {
        if (draft.selectedSubjectId == null) emptyList() else topics.filter { it.subjectId == draft.selectedSubjectId && !it.isArchived }
    }
    val activeActivities = remember(activityTypes) { activityTypes.filter { it.isActive } }
    val isReviewOriginSelected = !isLockedReview && draft.sourceType == SessionSourceType.REVIEW
    val selectedReviewTask = remember(pendingReviewTasks, draft.selectedReviewTaskId) {
        pendingReviewTasks.find { it.id == draft.selectedReviewTaskId }
    }
    val canConfirmSession = StartSessionContextHelper.canConfirm(isReviewOriginSelected, selectedReviewTask)

    fun buildContext(): SessionContext = StartSessionContextHelper.buildContext(
        draft = draft,
        initialContext = initialContext,
        activeSubjects = activeSubjects,
        filteredTopics = filteredTopics,
        activeActivities = activeActivities,
        selectedReviewTask = selectedReviewTask,
    )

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
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )

            // 1. Modalidade de estudo (Ciclo / Agenda / Livre, ou Revisão travada)
            if (isLockedReview) {
                StatusBadge(
                    text = "Revisão vinculada: ${initialContext.topicTitle ?: initialContext.subjectName ?: "Assunto"}",
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.testTag("start_session_locked_review_badge"),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Ao concluir este foco, a revisão será marcada como concluída automaticamente.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                val originOptions = listOf(
                    SessionSourceType.CYCLE to "Ciclo",
                    SessionSourceType.WEEKLY_SCHEDULE to "Agenda",
                    SessionSourceType.REVIEW to "Revisão",
                    SessionSourceType.FREE to "Livre",
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    originOptions.forEachIndexed { idx, (origin, label) ->
                        SegmentedButton(
                            selected = draft.sourceType == origin,
                            onClick = {
                                draft = StartSessionContextHelper.selectOrigin(
                                    draft = draft,
                                    origin = origin,
                                    activeCycleItems = activeCycleItems,
                                    todayScheduleBlocks = todayScheduleBlocks,
                                    pendingReviewTasks = pendingReviewTasks,
                                )
                            },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = originOptions.size),
                            icon = {},
                            modifier = Modifier.testTag("start_origin_${origin.name.lowercase()}"),
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            if (!isLockedReview && draft.sourceType == SessionSourceType.CYCLE) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Item do ciclo ativo", style = MaterialTheme.typography.titleSmall)
                    if (activeCycleItems.isEmpty()) {
                        Text(
                            "Nenhum item no ciclo ativo. Adicione em Estudos > Ciclos ou escolha Livre.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            activeCycleItems.forEach { item ->
                                FilterChip(
                                    selected = draft.selectedCycleItemId == item.id,
                                    onClick = { draft = StartSessionContextHelper.selectCycleItem(draft, item, topics) },
                                    label = { Text("${item.subjectName} (${item.accumulatedMinutes}/${item.targetMinutes}m)") },
                                )
                            }
                        }
                    }
                }
            }

            if (!isLockedReview && draft.sourceType == SessionSourceType.WEEKLY_SCHEDULE) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Bloco de hoje na agenda", style = MaterialTheme.typography.titleSmall)
                    if (todayScheduleBlocks.isEmpty()) {
                        Text(
                            "Nenhum bloco agendado para hoje. Ajuste em Estudos > Agendas ou escolha Livre.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            todayScheduleBlocks.forEach { block ->
                                FilterChip(
                                    selected = draft.selectedScheduleBlockId == block.id,
                                    onClick = { draft = StartSessionContextHelper.selectScheduleBlock(draft, block, topics) },
                                    label = { Text("${block.subjectName} (${block.targetMinutes}m)") },
                                )
                            }
                        }
                    }
                }
            }

            if (isReviewOriginSelected) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Revisões pendentes", style = MaterialTheme.typography.titleSmall)
                    if (pendingReviewTasks.isEmpty()) {
                        Text(
                            "Nenhuma revisão pendente.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("start_review_empty_state"),
                        )
                    } else {
                        pendingReviewTasks.forEach { task ->
                            val isSelected = draft.selectedReviewTaskId == task.id
                            val dueLabel = when {
                                task.dueDateEpochDay < todayEpochDay -> "Atrasada"
                                task.dueDateEpochDay == todayEpochDay -> "Hoje"
                                else -> DateUtils.formatDateShortBr(task.dueDateEpochDay)
                            }
                            Surface(
                                onClick = { draft = StartSessionContextHelper.selectReviewTask(draft, task) },
                                shape = MaterialTheme.shapes.medium,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLowest
                                },
                                border = androidx.compose.foundation.BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    },
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("start_review_item_${task.id}"),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = task.topicTitle,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${task.subjectName} · $dueLabel",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.History,
                                        contentDescription = null,
                                        tint = if (isSelected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. Disciplina
            if (!isLockedReview && !isReviewOriginSelected) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Disciplina", style = MaterialTheme.typography.titleSmall)
                    if (activeSubjects.isEmpty()) {
                        Text(
                            "Nenhuma disciplina cadastrada ainda. Você pode iniciar em modo livre.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            FilterChip(
                                selected = draft.selectedSubjectId == null,
                                onClick = { draft = StartSessionContextHelper.selectFreeSubject(draft) },
                                label = { Text("Livre") },
                            )
                            activeSubjects.forEach { subject ->
                                FilterChip(
                                    selected = draft.selectedSubjectId == subject.id,
                                    onClick = {
                                        draft = StartSessionContextHelper.selectSubject(
                                            draft = draft,
                                            subjectId = subject.id,
                                            topics = topics,
                                            activeCycleItems = activeCycleItems,
                                            todayScheduleBlocks = todayScheduleBlocks,
                                        )
                                    },
                                    label = { Text(subject.name) },
                                )
                            }
                        }
                    }
                }
            }

            // 3. Assunto (full list, no .take(12))
            if (filteredTopics.isNotEmpty() && !isLockedReview && !isReviewOriginSelected) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Assunto (opcional)", style = MaterialTheme.typography.titleSmall)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        FilterChip(
                            selected = draft.selectedTopicId == null,
                            onClick = { draft = StartSessionContextHelper.selectGeneralTopic(draft) },
                            label = { Text("Geral") },
                        )
                        filteredTopics.forEach { topic ->
                            FilterChip(
                                selected = draft.selectedTopicId == topic.id,
                                onClick = { draft = draft.copy(selectedTopicId = topic.id) },
                                label = { Text(topic.title) },
                                modifier = Modifier.testTag("start_topic_chip_${topic.id}"),
                            )
                        }
                    }
                }
            }

            // 4. Tipo de atividade (seleção exclusiva)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Tipo de atividade", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    activeActivities.forEach { activity ->
                        FilterChip(
                            selected = draft.selectedActivityId == activity.id,
                            onClick = { draft = StartSessionContextHelper.toggleActivity(draft, activity.id) },
                            label = { Text(activity.name) },
                            leadingIcon = {
                                Icon(
                                    imageVector = activityIcon(activity.iconName),
                                    contentDescription = null,
                                    modifier = Modifier.padding(start = 2.dp),
                                )
                            },
                            modifier = Modifier.testTag("start_activity_chip_${activity.id}"),
                        )
                    }
                }
            }

            // 5. Anotação opcional
            OutlinedTextField(
                value = draft.notes,
                onValueChange = { draft = draft.copy(notes = it) },
                label = { Text("Anotação (opcional)") },
                placeholder = { Text("Ex.: Ler até o art. 37, fazer 20 questões...") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("context_notes_input"),
                minLines = 2,
                maxLines = 4,
            )

            // 6. Agendar revisão (somente com assunto selecionado e fora de revisão)
            if (!isLockedReview && !isReviewOriginSelected && draft.selectedTopicId != null) {
                Surface(
                    onClick = { draft = draft.copy(requestReview = !draft.requestReview) },
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    modifier = Modifier.fillMaxWidth().testTag("context_schedule_review_row"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = draft.requestReview,
                            onCheckedChange = { draft = draft.copy(requestReview = it) },
                            modifier = Modifier.testTag("context_schedule_review_checkbox"),
                        )
                        Spacer(Modifier.width(4.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Agendar revisão ao concluir", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "As datas só serão confirmadas se você finalizar o foco.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        onApplyContext(buildContext())
                        onDismiss()
                    },
                    enabled = canConfirmSession,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("context_apply_button"),
                ) {
                    Text("Aplicar")
                }
                Button(
                    onClick = {
                        onStartFocus(buildContext())
                        onDismiss()
                    },
                    enabled = canConfirmSession,
                    modifier = Modifier
                        .weight(1.3f)
                        .height(48.dp)
                        .testTag("context_start_focus_button"),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Iniciar foco")
                }
            }
        }
    }
}
