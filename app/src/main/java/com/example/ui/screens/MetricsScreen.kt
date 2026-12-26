package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.DateUtils
import com.example.domain.MetricsPeriod
import com.example.domain.StudySession
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.QuietCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.components.adaptiveOutlineColor
import com.example.ui.components.subjectAccentColor
import com.example.ui.screens.metrics.EditSessionNoteDialog
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun MetricsScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
) {
    val period by viewModel.selectedMetricsPeriod.collectAsStateWithLifecycle()
    val metrics by viewModel.metrics.collectAsStateWithLifecycle()
    val history by viewModel.sessionHistory.collectAsStateWithLifecycle()
    val subjects by viewModel.subjects.collectAsStateWithLifecycle()

    var editingSession by remember { mutableStateOf<StudySession?>(null) }
    var sessionToDelete by remember { mutableStateOf<StudySession?>(null) }
    val listState = rememberLazyListState()

    LaunchedEffect(
        listState,
        history.items.size,
        history.hasMore,
        history.isLoadingMore,
        history.isInitialLoading,
    ) {
        snapshotFlow {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            val totalItems = listState.layoutInfo.totalItemsCount
            totalItems > 0 && lastVisible >= totalItems - 5
        }
            .distinctUntilChanged()
            .collect { nearEnd ->
                if (nearEnd && history.hasMore && !history.isLoadingMore && !history.isInitialLoading) {
                    viewModel.loadNextSessionsPage()
                }
            }
    }

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Text("Métricas", style = MaterialTheme.typography.headlineLarge)
            }

            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MetricsPeriod.entries.forEach { p ->
                        FilterChip(
                            selected = period == p,
                            onClick = { viewModel.selectMetricsPeriod(p) },
                            label = { Text(p.label) },
                            modifier = Modifier.testTag("metrics_period_${p.name.lowercase()}"),
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    KpiCard(
                        label = "Tempo estudado",
                        value = DateUtils.formatDurationHuman(metrics.totalFocusedSeconds),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("metrics_kpi_total_time"),
                    )
                    KpiCard(
                        label = "Pomodoros",
                        value = "${metrics.totalPomodoros}",
                        modifier = Modifier
                            .weight(1f)
                            .testTag("metrics_kpi_pomodoros"),
                    )
                    KpiCard(
                        label = "Sequência",
                        value = "${metrics.currentStreakDays}d",
                        modifier = Modifier
                            .weight(1f)
                            .testTag("metrics_kpi_streak"),
                    )
                }
            }

            if (metrics.bySubject.isNotEmpty()) {
                item {
                    QuietCard {
                        Text("Distribuição por disciplina", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(12.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            val track = MaterialTheme.colorScheme.surfaceContainerHigh
                            metrics.bySubject.forEach { item ->
                                val barColor = subjectAccentColor(item.colorToken)
                                val barOutline = adaptiveOutlineColor(barColor, track)
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(item.subjectName, style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            "${DateUtils.formatDurationHuman(item.totalSeconds)} · ${(item.sharePercent * 100).toInt()}%",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Canvas(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(10.dp),
                                    ) {
                                        val radius = CornerRadius(size.height / 2f, size.height / 2f)
                                        drawRoundRect(color = track, size = size, cornerRadius = radius)
                                        val fillW = (size.width * item.sharePercent).coerceIn(0f, size.width)
                                        if (fillW > 0f) {
                                            drawRoundRect(
                                                color = barColor,
                                                size = Size(fillW, size.height),
                                                cornerRadius = radius,
                                            )
                                            if (barOutline != null) {
                                                drawRoundRect(
                                                    color = barOutline,
                                                    size = Size(fillW, size.height),
                                                    cornerRadius = radius,
                                                    style = Stroke(width = 1.dp.toPx()),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                SectionHeader(title = "Histórico (${period.label})")
                if (subjects.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilterChip(
                            selected = history.filterSubjectId == null,
                            onClick = { viewModel.selectHistorySubjectFilter(null) },
                            label = { Text("Todas") },
                            modifier = Modifier.testTag("metrics_subject_filter_all"),
                        )
                        subjects.forEach { s ->
                            FilterChip(
                                selected = history.filterSubjectId == s.id,
                                onClick = { viewModel.selectHistorySubjectFilter(s.id) },
                                label = { Text(s.name) },
                                modifier = Modifier.testTag("metrics_subject_filter_${s.id}"),
                            )
                        }
                    }
                }
            }

            if (history.isInitialLoading && history.items.isEmpty()) {
                item(key = "history_initial_loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp)
                            .testTag("metrics_history_initial_loading"),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }
            } else if (history.items.isEmpty()) {
                item {
                    EmptyStateView(
                        icon = Icons.Rounded.BarChart,
                        title = "Sem sessões neste período",
                        subtitle = "Conclua uma sessão de Foco para acompanhar sua evolução aqui.",
                    )
                }
            } else {
                items(history.items, key = { it.id }) { session ->
                    QuietCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = listOfNotNull(
                                        session.subjectName ?: "Sessão livre",
                                        session.topicTitle,
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = buildString {
                                        append(DateUtils.formatDateTimeBr(session.startedAtMillis))
                                        append(" · ")
                                        append(DateUtils.formatDurationHuman(session.durationSeconds))
                                        session.activityTypeName?.let { append(" · $it") }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            StatusBadge(
                                text = session.status.label,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (session.notes.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = session.notes,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            IconButton(onClick = { editingSession = session }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Editar anotação")
                            }
                            IconButton(onClick = { sessionToDelete = session }) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Excluir sessão",
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
                if (history.isLoadingMore) {
                    item(key = "history_loading_more") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp)
                                .testTag("metrics_history_loading_more"),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }
            }
        }
    }

    editingSession?.let { session ->
        EditSessionNoteDialog(
            session = session,
            onSave = { notes ->
                viewModel.updateSessionNotes(session.id, notes)
                editingSession = null
            },
            onDismiss = { editingSession = null },
        )
    }

    sessionToDelete?.let { session ->
        ConfirmDeleteDialog(
            title = "Excluir sessão?",
            message = "Este registro será removido permanentemente das suas métricas.",
            onConfirm = {
                viewModel.deleteSession(session.id)
                sessionToDelete = null
            },
            onDismiss = { sessionToDelete = null },
        )
    }
}

@Composable
private fun KpiCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    QuietCard(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}
