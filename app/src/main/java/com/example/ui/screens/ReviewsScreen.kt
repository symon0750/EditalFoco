package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.DateUtils
import com.example.domain.ReviewSequenceCalculator
import com.example.domain.TopicReviewSummary
import com.example.ui.components.EmptyStateView
import com.example.ui.components.QuietCard
import com.example.ui.components.ReviewMigrationGate
import com.example.ui.components.SimpleReviewSheet
import com.example.ui.components.StatusBadge
import com.example.ui.components.SubjectColorDot
import com.example.ui.components.TopicReviewDetailSheet
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.viewmodel.MainViewModel

private enum class ReviewFilter {
    ALL,
    OVERDUE,
    TODAY,
}

@Composable
internal fun ReviewsSectionContent(
    viewModel: MainViewModel,
) {
    val migrationState by viewModel.reviewMigrationState.collectAsStateWithLifecycle()
    val subjects by viewModel.subjects.collectAsStateWithLifecycle()
    val topics by viewModel.allTopics.collectAsStateWithLifecycle()
    var today by remember { mutableLongStateOf(DateUtils.todayEpochDay()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val nowDay = DateUtils.todayEpochDay()
                if (nowDay != today) today = nowDay
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val summaries by remember(viewModel, today) {
        viewModel.observeTopicReviewSummaries(today)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    var activeFilter by remember { mutableStateOf(ReviewFilter.ALL) }
    var selectedTopicId by remember { mutableStateOf<Long?>(null) }
    var schedulingTopicId by remember { mutableStateOf<Long?>(null) }
    var showSimpleSheet by remember { mutableStateOf(false) }

    ReviewMigrationGate(
        state = migrationState,
        onRetry = { viewModel.retryReviewIntervalsMigration() },
    ) {
        val activeSubjectsById = remember(subjects) { subjects.associateBy { it.id } }
        val activeTopicsById = remember(topics) { topics.associateBy { it.id } }

        val overdueCount = remember(summaries) { summaries.count { it.hasOverdue } }
        val todayCount = remember(summaries) { summaries.count { it.hasToday } }

        val filteredSummaries = remember(summaries, activeFilter) {
            when (activeFilter) {
                ReviewFilter.ALL -> summaries
                ReviewFilter.OVERDUE -> summaries.filter { it.hasOverdue }
                ReviewFilter.TODAY -> summaries.filter { it.hasToday }
            }
        }

        val groupedBySubject = remember(filteredSummaries) {
            filteredSummaries
                .groupBy { it.subjectId }
                .entries
                .sortedBy { it.value.firstOrNull()?.subjectName.orEmpty() }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Top clickable filter indicators (Atrasadas / Hoje / Todos)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ReviewFilterChipCard(
                    label = "Atrasadas",
                    count = overdueCount,
                    selected = activeFilter == ReviewFilter.OVERDUE,
                    isWarning = overdueCount > 0,
                    onClick = {
                        activeFilter = if (activeFilter == ReviewFilter.OVERDUE) ReviewFilter.ALL else ReviewFilter.OVERDUE
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("reviews_filter_overdue"),
                )
                ReviewFilterChipCard(
                    label = "Hoje",
                    count = todayCount,
                    selected = activeFilter == ReviewFilter.TODAY,
                    isWarning = false,
                    onClick = {
                        activeFilter = if (activeFilter == ReviewFilter.TODAY) ReviewFilter.ALL else ReviewFilter.TODAY
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("reviews_filter_today"),
                )
                ReviewFilterChipCard(
                    label = "Todos",
                    count = summaries.size,
                    selected = activeFilter == ReviewFilter.ALL,
                    isWarning = false,
                    onClick = { activeFilter = ReviewFilter.ALL },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("reviews_filter_all"),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                FilledTonalButton(
                    onClick = {
                        schedulingTopicId = null
                        showSimpleSheet = true
                    },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("reviews_add_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Agendar revisão")
                }
            }

            if (summaries.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Rounded.History,
                    title = "Nenhum assunto cadastrado",
                    subtitle = "Cadastre disciplinas e assuntos para configurar intervalos individuais de revisão.",
                )
            } else if (groupedBySubject.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Rounded.History,
                    title = if (activeFilter == ReviewFilter.OVERDUE) {
                        "Nenhuma revisão atrasada"
                    } else {
                        "Nenhuma revisão para hoje"
                    },
                    subtitle = "Toque em \"Todos\" para ver todos os assuntos e ajustar seus intervalos.",
                )
            } else {
                groupedBySubject.forEach { (_, subjectSummaries) ->
                    val first = subjectSummaries.firstOrNull() ?: return@forEach
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(top = 4.dp),
                        ) {
                            SubjectColorDot(
                                token = first.subjectColorToken,
                                size = 10.dp,
                                surfaceColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            )
                            Text(
                                text = first.subjectName,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        subjectSummaries.forEach { summary ->
                            TopicReviewRowCard(
                                summary = summary,
                                today = today,
                                onClick = { selectedTopicId = summary.topicId },
                            )
                        }
                    }
                }
            }
        }

        val selectedTopic = selectedTopicId?.let { id -> activeTopicsById[id] }
        if (selectedTopic != null) {
            val topicTasks by remember(viewModel, selectedTopic.id) {
                viewModel.observeReviewTasksForTopic(selectedTopic.id)
            }.collectAsStateWithLifecycle(initialValue = emptyList())
            TopicReviewDetailSheet(
                topic = selectedTopic,
                subject = activeSubjectsById[selectedTopic.subjectId],
                tasks = topicTasks,
                todayEpochDay = today,
                onSaveIntervals = { intervals ->
                    viewModel.updateTopicReviewIntervals(selectedTopic.id, intervals)
                },
                onScheduleReview = {
                    schedulingTopicId = selectedTopic.id
                    showSimpleSheet = true
                },
                onCompleteTask = { taskId -> viewModel.completeReviewTask(taskId) },
                onSnoozeTask = { taskId, days -> viewModel.snoozeReviewTask(taskId, days) },
                onSkipTask = { taskId -> viewModel.skipReviewTask(taskId) },
                onDeleteTask = { taskId -> viewModel.deleteReviewTask(taskId) },
                onDismiss = { selectedTopicId = null },
            )
        }

        if (showSimpleSheet) {
            val initialSubjectId = schedulingTopicId?.let { id -> activeTopicsById[id]?.subjectId }
            SimpleReviewSheet(
                subjects = subjects,
                topics = topics,
                observePendingDueDays = viewModel::observePendingDueDaysForTopic,
                migrationState = migrationState,
                onRetryMigration = { viewModel.retryReviewIntervalsMigration() },
                initialSubjectId = initialSubjectId,
                initialTopicId = schedulingTopicId,
                onSaveTopicIntervals = { tId, intervals ->
                    viewModel.updateTopicReviewIntervals(tId, intervals)
                },
                onConfirmSave = { tId, drafts ->
                    viewModel.saveSelectedReviews(tId, drafts) {
                        showSimpleSheet = false
                        schedulingTopicId = null
                    }
                },
                onDismiss = {
                    showSimpleSheet = false
                    schedulingTopicId = null
                },
            )
        }
    }
}

@Composable
private fun ReviewFilterChipCard(
    label: String,
    count: Int,
    selected: Boolean,
    isWarning: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sem = LocalSemanticColors.current
    val containerColor = when {
        selected && isWarning -> sem.warningContainer
        selected -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerLowest
    }
    val contentColor = when {
        selected && isWarning -> sem.warning
        selected -> MaterialTheme.colorScheme.onPrimaryContainer
        isWarning -> sem.warning
        else -> MaterialTheme.colorScheme.onSurface
    }
    val borderColor = when {
        selected && isWarning -> sem.warning
        selected -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
        modifier = modifier
            .heightIn(min = 56.dp)
            .semantics { this.selected = selected },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun TopicReviewRowCard(
    summary: TopicReviewSummary,
    today: Long,
    onClick: () -> Unit,
) {
    val sem = LocalSemanticColors.current
    val intervals = remember(summary.reviewIntervalsCsv) {
        ReviewSequenceCalculator.parseValidIntervalsCsv(summary.reviewIntervalsCsv)
    }
    val nextDue = summary.nextPendingDueDay
    val isOverdue = nextDue != null && nextDue < today
    val isToday = nextDue != null && nextDue == today

    val badgeText = when {
        isOverdue -> "Atrasada"
        isToday -> "Hoje"
        nextDue != null -> DateUtils.formatDateShortBr(nextDue)
        intervals.isEmpty() -> "Sem intervalos"
        else -> "Em dia"
    }
    val badgeBg = when {
        isOverdue -> sem.warningContainer
        isToday -> MaterialTheme.colorScheme.primaryContainer
        intervals.isEmpty() -> MaterialTheme.colorScheme.surfaceContainerHighest
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val badgeFg = when {
        isOverdue -> sem.warning
        isToday -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    QuietCard(
        onClick = onClick,
        modifier = Modifier.testTag("review_topic_card_${summary.topicId}"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(summary.topicTitle, style = MaterialTheme.typography.titleMedium)
                val summaryParts = buildList {
                    if (intervals.isEmpty()) {
                        add("Toque para escolher intervalos")
                    } else {
                        add(intervals.joinToString(" · ") + "d")
                    }
                    if (summary.completedCount > 0) {
                        add("${summary.completedCount} concluída(s)")
                    }
                }
                Text(
                    text = summaryParts.joinToString("  •  "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            StatusBadge(
                text = badgeText,
                containerColor = badgeBg,
                contentColor = badgeFg,
            )
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "Abrir detalhes de revisão de ${summary.topicTitle}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
