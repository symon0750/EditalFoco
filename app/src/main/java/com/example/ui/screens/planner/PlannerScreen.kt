package com.example.ui.screens.planner

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.screens.ReviewsSectionContent
import com.example.ui.viewmodel.MainViewModel

@Composable
fun PlannerScreen(
    viewModel: MainViewModel,
    initialSectionIndex: Int = 0,
    modifier: Modifier = Modifier,
) {
    var expandedSubjects by remember { mutableStateOf(initialSectionIndex == 0) }
    var expandedCycles by remember { mutableStateOf(initialSectionIndex == 1) }
    var expandedSchedules by remember { mutableStateOf(initialSectionIndex == 2) }
    var expandedReviews by remember { mutableStateOf(initialSectionIndex == 3) }

    LaunchedEffect(initialSectionIndex) {
        when (initialSectionIndex) {
            0 -> expandedSubjects = true
            1 -> expandedCycles = true
            2 -> expandedSchedules = true
            3 -> expandedReviews = true
        }
    }

    val subjects by viewModel.subjects.collectAsStateWithLifecycle()
    val cycles by viewModel.cycles.collectAsStateWithLifecycle()
    val schedules by viewModel.schedules.collectAsStateWithLifecycle()
    val pendingReviewsToday by viewModel.pendingReviewsTodayCount.collectAsStateWithLifecycle()

    val activeCycleName = remember(cycles) { cycles.firstOrNull { it.isActive }?.name }
    val activeScheduleName = remember(schedules) { schedules.firstOrNull { it.isActive }?.name }

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    text = "Estudos",
                    style = MaterialTheme.typography.headlineLarge,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }

            item(key = "accordion_subjects") {
                StudiesAccordionCard(
                    title = "Disciplinas",
                    summary = "${subjects.size} cadastrada(s)",
                    icon = Icons.Rounded.MenuBook,
                    expanded = expandedSubjects,
                    headerTestTag = "studies_accordion_subjects",
                    onToggle = { expandedSubjects = !expandedSubjects },
                ) {
                    SubjectsSectionContent(
                        subjects = subjects,
                        viewModel = viewModel,
                    )
                }
            }

            item(key = "accordion_cycles") {
                StudiesAccordionCard(
                    title = "Ciclos",
                    summary = activeCycleName?.let { "Ativo: $it" } ?: "${cycles.size} ciclo(s)",
                    icon = Icons.Rounded.Autorenew,
                    expanded = expandedCycles,
                    headerTestTag = "studies_accordion_cycles",
                    onToggle = { expandedCycles = !expandedCycles },
                ) {
                    CyclesSectionContent(
                        cycles = cycles,
                        subjects = subjects,
                        viewModel = viewModel,
                    )
                }
            }

            item(key = "accordion_schedules") {
                StudiesAccordionCard(
                    title = "Agendas",
                    summary = activeScheduleName?.let { "Ativa: $it" } ?: "${schedules.size} agenda(s)",
                    icon = Icons.Rounded.Event,
                    expanded = expandedSchedules,
                    headerTestTag = "studies_accordion_schedules",
                    onToggle = { expandedSchedules = !expandedSchedules },
                ) {
                    SchedulesSectionContent(
                        schedules = schedules,
                        subjects = subjects,
                        viewModel = viewModel,
                    )
                }
            }

            item(key = "accordion_reviews") {
                StudiesAccordionCard(
                    title = "Revisões",
                    summary = if (pendingReviewsToday > 0) "$pendingReviewsToday para hoje" else "Em dia",
                    icon = Icons.Rounded.History,
                    expanded = expandedReviews,
                    headerTestTag = "studies_accordion_reviews",
                    onToggle = { expandedReviews = !expandedReviews },
                ) {
                    ReviewsSectionContent(
                        viewModel = viewModel,
                    )
                }
            }
        }
    }
}

@Composable
private fun StudiesAccordionCard(
    title: String,
    summary: String,
    icon: ImageVector,
    expanded: Boolean,
    headerTestTag: String,
    onToggle: () -> Unit,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Surface(
                onClick = onToggle,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(headerTestTag),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleMedium)
                        Text(
                            summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (expanded) "Recolher $title" else "Expandir $title",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                ) {
                    content()
                }
            }
        }
    }
}
