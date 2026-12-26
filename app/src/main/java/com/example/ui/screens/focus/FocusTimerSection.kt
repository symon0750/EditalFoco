package com.example.ui.screens.focus

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.DateUtils
import com.example.domain.PomodoroState
import com.example.domain.PomodoroTick
import com.example.domain.SessionMode
import com.example.domain.UserSettings
import com.example.ui.theme.TimerTextStyle
import kotlinx.coroutines.flow.StateFlow

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FocusTimerSection(
    state: PomodoroState,
    settings: UserSettings,
    modes: List<SessionMode>,
    pagerState: PagerState,
    accentColor: Color,
    timerSettingsLabel: String,
    isRunning: Boolean,
    isPaused: Boolean,
    onOpenTimerSettings: () -> Unit,
    onStopClick: () -> Unit,
    onPlayPauseClick: () -> Unit,
    onSkipClick: () -> Unit,
    timerTickFlow: StateFlow<PomodoroTick>? = null,
) {
    val cs = MaterialTheme.colorScheme

    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxWidth().testTag("timer_mode_pager"),
    ) { pageIdx ->
        val pageMode = modes[pageIdx]
        val pageAccent = when (pageMode) {
            SessionMode.FOCUS -> cs.primary
            SessionMode.SHORT_BREAK -> cs.tertiary
            SessionMode.LONG_BREAK -> cs.secondary
        }
        val isCurrentPage = pageMode == state.mode
        val tick = if (isCurrentPage && timerTickFlow != null) {
            timerTickFlow.collectAsStateWithLifecycle().value
        } else {
            null
        }
        val displayMillis = if (isCurrentPage) {
            tick?.remainingMillis ?: state.remainingMillis
        } else {
            settings.pomodoro.durationMinutes(pageMode) * 60_000L
        }
        val displayProgress = if (isCurrentPage) {
            tick?.progress ?: state.progress
        } else 0f

        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.76f)
                    .widthIn(max = 280.dp)
                    .aspectRatio(1f)
                    .clip(CircleShape)
                    .combinedClickable(
                        onClick = {},
                        onLongClick = onOpenTimerSettings,
                        onLongClickLabel = timerSettingsLabel,
                    )
                    .semantics {
                        customActions = listOf(
                            CustomAccessibilityAction(timerSettingsLabel) {
                                onOpenTimerSettings()
                                true
                            },
                        )
                    }
                    .testTag(if (isCurrentPage) "timer_ring_longpress" else "timer_ring_${pageMode.name.lowercase()}"),
                contentAlignment = Alignment.Center,
            ) {
                val trackColor = cs.surfaceContainerHigh
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeWidth = 10.dp.toPx()
                    val inset = strokeWidth / 2f
                    val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                    drawArc(
                        color = trackColor,
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                    )
                    drawArc(
                        color = pageAccent,
                        startAngle = -90f,
                        sweepAngle = displayProgress * 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = DateUtils.formatTimerMmSs(displayMillis),
                        style = TimerTextStyle,
                        color = cs.onBackground,
                        modifier = if (isCurrentPage) Modifier.testTag("timer_display") else Modifier,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = when {
                            isCurrentPage && isRunning -> if (pageMode == SessionMode.FOCUS) "Em foco" else "Descansando"
                            isCurrentPage && isPaused -> "Pausado"
                            else -> pageMode.label
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = cs.onSurfaceVariant,
                    )
                    if (isCurrentPage) {
                        state.context.topicTitle?.let { topic ->
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = topic,
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 32.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    Spacer(Modifier.height(18.dp))

    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(state.cyclesBeforeLongBreak.coerceIn(1, 12)) { idx ->
            val filled = idx < state.completedFocusInRound
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(if (filled) accentColor else cs.surfaceContainerHighest),
            )
        }
    }
    Spacer(Modifier.height(6.dp))
    Text(
        text = "Hoje: ${state.todayCompletedPomodoros}/${state.dailyGoalPomodoros} pomodoros · ${DateUtils.formatDurationHuman(state.todayFocusedSeconds)}",
        style = MaterialTheme.typography.bodySmall,
        color = cs.onSurfaceVariant,
        modifier = Modifier.testTag("focus_today_goal_text"),
    )

    Spacer(Modifier.height(20.dp))

    Row(
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilledTonalIconButton(
            onClick = onStopClick,
            enabled = isRunning || isPaused,
            modifier = Modifier.size(56.dp).testTag("timer_stop_button"),
        ) {
            Icon(Icons.Rounded.Stop, contentDescription = stringResource(R.string.cd_timer_stop))
        }

        FilledIconButton(
            onClick = onPlayPauseClick,
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = accentColor,
                contentColor = cs.onPrimary,
            ),
            modifier = Modifier.size(76.dp).testTag("timer_play_pause_button"),
        ) {
            Icon(
                imageVector = if (isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (isRunning) {
                    stringResource(R.string.cd_timer_pause)
                } else {
                    stringResource(R.string.cd_timer_play)
                },
                modifier = Modifier.size(36.dp),
            )
        }

        FilledTonalIconButton(
            onClick = onSkipClick,
            modifier = Modifier.size(56.dp).testTag("timer_skip_button"),
        ) {
            Icon(Icons.Rounded.SkipNext, contentDescription = stringResource(R.string.cd_timer_skip))
        }
    }
}
