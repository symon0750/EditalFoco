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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.DateUtils
import com.example.domain.ReviewMigrationState
import com.example.domain.ReviewSequenceCalculator
import com.example.domain.ReviewStatus
import com.example.domain.ReviewTask
import com.example.domain.ScheduledReviewDraft
import com.example.domain.Subject
import com.example.domain.Topic
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SimpleReviewSheet(
    subjects: List<Subject>,
    topics: List<Topic>,
    existingTasks: List<ReviewTask> = emptyList(),
    observePendingDueDays: ((Long) -> Flow<Set<Long>>)? = null,
    migrationState: ReviewMigrationState = ReviewMigrationState.COMPLETED,
    onRetryMigration: () -> Unit = {},
    initialSubjectId: Long? = null,
    initialTopicId: Long? = null,
    onSaveTopicIntervals: (topicId: Long, intervals: List<Int>) -> Unit = { _, _ -> },
    onConfirmSave: (topicId: Long, selectedDrafts: List<ScheduledReviewDraft>) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val today = remember { DateUtils.todayEpochDay() }
    val lockTopic = initialTopicId != null

    var selectedSubjectId by remember(initialSubjectId, initialTopicId) {
        mutableStateOf(
            initialSubjectId ?: topics.find { it.id == initialTopicId }?.subjectId ?: subjects.firstOrNull()?.id,
        )
    }
    var selectedTopicId by remember(initialTopicId) { mutableStateOf(initialTopicId) }
    var modeIdx by remember { mutableIntStateOf(0) } // 0 = Automático, 1 = Manual
    var pickerIntervals by remember(selectedTopicId) { mutableStateOf<Set<Int>>(emptySet()) }
    var manualEpochDay by remember { mutableLongStateOf(today + 1L) }
    var manualNote by remember { mutableStateOf("") }
    var showDatePicker by remember { mutableStateOf(false) }

    val subjectTopics = remember(topics, selectedSubjectId) {
        if (selectedSubjectId == null) emptyList() else topics.filter { it.subjectId == selectedSubjectId && !it.isArchived }
    }
    val chosenTopic = remember(topics, selectedTopicId) {
        topics.find { it.id == selectedTopicId }
    }
    val observedPendingDays by remember(observePendingDueDays, selectedTopicId) {
        val tid = selectedTopicId
        if (observePendingDueDays != null && tid != null) observePendingDueDays(tid)
        else flowOf(emptySet())
    }.collectAsStateWithLifecycle(initialValue = emptySet())
    val existingPendingDays = remember(observePendingDueDays, observedPendingDays, existingTasks, selectedTopicId) {
        when {
            selectedTopicId == null -> emptySet()
            observePendingDueDays != null -> observedPendingDays
            else -> existingTasks
                .filter { it.topicId == selectedTopicId && it.status == ReviewStatus.PENDING }
                .map { it.dueDateEpochDay }
                .toSet()
        }
    }
    val configuredIntervals = remember(chosenTopic?.reviewIntervalsCsv) {
        ReviewSequenceCalculator.parseValidIntervalsCsv(chosenTopic?.reviewIntervalsCsv)
    }
    val needsIntervalSetup = chosenTopic != null && configuredIntervals.isEmpty()

    val effectiveCsv = remember(needsIntervalSetup, chosenTopic?.reviewIntervalsCsv, pickerIntervals) {
        if (needsIntervalSetup) {
            ReviewSequenceCalculator.formatIntervalsCsv(pickerIntervals)
        } else {
            chosenTopic?.reviewIntervalsCsv.orEmpty()
        }
    }
    val initialDraft = remember(effectiveCsv, today) {
        ReviewSequenceCalculator.initialDraft(effectiveCsv, today)
    }
    val autoAlreadyPending = initialDraft != null && initialDraft.dueDateEpochDay in existingPendingDays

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
            Text("Agendar revisão", style = MaterialTheme.typography.headlineSmall)

            ReviewMigrationGate(
                state = migrationState,
                onRetry = onRetryMigration,
            ) {
                if (lockTopic && chosenTopic != null) {
                    Text(
                        text = chosenTopic.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Disciplina", style = MaterialTheme.typography.labelLarge)
                        if (subjects.isEmpty()) {
                            Text(
                                "Cadastre uma disciplina e um assunto primeiro.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                subjects.forEach { subject ->
                                    FilterChip(
                                        selected = selectedSubjectId == subject.id,
                                        onClick = {
                                            selectedSubjectId = subject.id
                                            if (topics.none { it.id == selectedTopicId && it.subjectId == subject.id }) {
                                                selectedTopicId = null
                                            }
                                        },
                                        label = { Text(subject.name) },
                                    )
                                }
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Assunto", style = MaterialTheme.typography.labelLarge)
                        if (subjectTopics.isEmpty()) {
                            Text(
                                "Nenhum assunto nesta disciplina. Adicione um assunto em Estudos > Disciplinas.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                subjectTopics.forEach { topic ->
                                    FilterChip(
                                        selected = selectedTopicId == topic.id,
                                        onClick = { selectedTopicId = topic.id },
                                        label = { Text(topic.title) },
                                        modifier = Modifier.testTag("simple_review_topic_${topic.id}"),
                                    )
                                }
                            }
                        }
                    }
                }

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    listOf("Automático", "Manual").forEachIndexed { idx, label ->
                        SegmentedButton(
                            selected = modeIdx == idx,
                            onClick = { modeIdx = idx },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = 2),
                            modifier = Modifier.testTag(if (idx == 0) "simple_review_mode_auto" else "simple_review_mode_manual"),
                        ) {
                            Text(label, maxLines = 1)
                        }
                    }
                }

                if (modeIdx == 0) {
                    if (chosenTopic == null) {
                        Text(
                            text = "Selecione um assunto para ver ou configurar seus intervalos de revisão.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        if (needsIntervalSetup) {
                            Text(
                                text = "Escolha os intervalos de revisão deste assunto:",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            ReviewIntervalsGrid(
                                selectedIntervals = pickerIntervals,
                                onToggleInterval = { days ->
                                    pickerIntervals = if (days in pickerIntervals) {
                                        pickerIntervals - days
                                    } else {
                                        pickerIntervals + days
                                    }
                                },
                            )
                        }
                        if (initialDraft != null) {
                            val preview = ReviewSequenceCalculator.previewSequence(effectiveCsv)
                            QuietCard {
                                Text(
                                    text = "1ª revisão: ${DateUtils.formatDateBr(initialDraft.dueDateEpochDay)} (D+${initialDraft.intervalDays})",
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.testTag("simple_review_initial_date_text"),
                                )
                                Text(
                                    text = if (autoAlreadyPending) {
                                        "Já existe revisão pendente nesta data."
                                    } else {
                                        "Sequência: $preview"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (autoAlreadyPending) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                } else {
                    val alreadyScheduled = manualEpochDay in existingPendingDays
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("simple_review_date_button"),
                    ) {
                        Icon(Icons.Rounded.CalendarMonth, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Data: ${DateUtils.formatDateBr(manualEpochDay)}")
                    }
                    if (alreadyScheduled) {
                        Text(
                            text = "Já existe revisão pendente deste assunto nesta data.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    OutlinedTextField(
                        value = manualNote,
                        onValueChange = { manualNote = it },
                        label = { Text("Observação curta (opcional)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("simple_review_note_input"),
                    )
                }

                Spacer(Modifier.height(4.dp))

                val draftsToSave = if (modeIdx == 0) {
                    if (initialDraft != null && !autoAlreadyPending) listOf(initialDraft) else emptyList()
                } else {
                    if (manualEpochDay in existingPendingDays) emptyList()
                    else listOf(
                        ScheduledReviewDraft(
                            stageIndex = 0,
                            intervalDays = (manualEpochDay - today).toInt().coerceAtLeast(0),
                            dueDateEpochDay = manualEpochDay,
                            rationale = manualNote.trim().ifEmpty { "Revisão manual" },
                        ),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                    ) {
                        Text("Cancelar")
                    }
                    Button(
                        onClick = {
                            val tid = selectedTopicId ?: return@Button
                            if (modeIdx == 0 && needsIntervalSetup && pickerIntervals.isNotEmpty()) {
                                onSaveTopicIntervals(tid, pickerIntervals.toList())
                            }
                            onConfirmSave(tid, draftsToSave)
                        },
                        enabled = selectedTopicId != null && draftsToSave.isNotEmpty(),
                        modifier = Modifier
                            .weight(1.3f)
                            .height(48.dp)
                            .testTag("simple_review_save_button"),
                    ) {
                        Text(if (modeIdx == 0 && needsIntervalSetup) "Salvar e agendar" else "Agendar")
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = manualEpochDay * 86_400_000L,
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            manualEpochDay = millis / 86_400_000L
                        }
                        showDatePicker = false
                    },
                ) { Text("Selecionar") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancelar") }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}
