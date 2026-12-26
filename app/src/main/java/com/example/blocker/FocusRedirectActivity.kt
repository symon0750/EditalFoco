package com.example.blocker

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.EditalFocoApp
import com.example.MainActivity
import com.example.R
import com.example.domain.DateUtils
import com.example.domain.PomodoroState
import com.example.domain.PomodoroTick
import com.example.domain.TimerStatus
import com.example.ui.theme.EditalFocoTheme
import com.example.ui.theme.TimerTextStyle

class FocusRedirectActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val blockedLabel = intent.getStringExtra(EXTRA_BLOCKED_LABEL) ?: "este aplicativo"
        val app = application as? EditalFocoApp
        setContent {
            EditalFocoTheme {
                val controller = app?.container?.pomodoroController
                val pomodoroState by if (controller != null) {
                    controller.state.collectAsStateWithLifecycle()
                } else {
                    androidx.compose.runtime.remember {
                        androidx.compose.runtime.mutableStateOf(
                            PomodoroState(
                                remainingMillis = intent.getLongExtra(EXTRA_REMAINING_MILLIS, 0L),
                            ),
                        )
                    }
                }
                val fallbackRemaining = intent.getLongExtra(EXTRA_REMAINING_MILLIS, 0L)
                val pomodoroTick = if (controller != null) {
                    controller.tick.collectAsStateWithLifecycle().value
                } else {
                    androidx.compose.runtime.remember(fallbackRemaining) {
                        PomodoroTick(remainingMillis = fallbackRemaining, totalMillis = fallbackRemaining.coerceAtLeast(1L))
                    }
                }
                val fallbackSubject = intent.getStringExtra(EXTRA_SUBJECT_NAME)
                RedirectScreen(
                    blockedLabel = blockedLabel,
                    pomodoroState = pomodoroState,
                    pomodoroTick = pomodoroTick,
                    fallbackSubjectName = fallbackSubject,
                    onReturn = { openFocusAndFinish() },
                    onPauseAndReturn = {
                        if (controller != null && pomodoroState.status == TimerStatus.RUNNING) {
                            controller.togglePlayPause()
                        }
                        openFocusAndFinish()
                    },
                )
            }
        }
    }

    private fun openFocusAndFinish() {
        val main = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_tab", "focus")
        }
        startActivity(main)
        finish()
    }

    companion object {
        const val EXTRA_BLOCKED_LABEL = "blocked_label"
        const val EXTRA_REMAINING_MILLIS = "remaining_millis"
        const val EXTRA_SUBJECT_NAME = "subject_name"
    }
}

@Composable
internal fun RedirectScreen(
    blockedLabel: String,
    pomodoroState: PomodoroState,
    fallbackSubjectName: String? = null,
    onReturn: () -> Unit,
    onPauseAndReturn: (() -> Unit)? = null,
    pomodoroTick: PomodoroTick? = null,
) {
    val cs = MaterialTheme.colorScheme
    val displayRemaining = pomodoroTick?.remainingMillis ?: pomodoroState.remainingMillis
    val displayProgress = pomodoroTick?.progress ?: pomodoroState.progress
    val subjectLabel = pomodoroState.context.subjectName ?: fallbackSubjectName
    val contextParts = listOfNotNull(
        subjectLabel,
        pomodoroState.context.topicTitle,
        pomodoroState.context.activityTypeName,
    )
    Scaffold { innerPadding ->
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            color = cs.background,
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 440.dp)
                        .padding(horizontal = 28.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(cs.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = cs.onPrimaryContainer,
                            modifier = Modifier.size(36.dp),
                        )
                    }
                    Spacer(Modifier.height(20.dp))
                    Text(
                        text = stringResource(R.string.redirect_title),
                        style = MaterialTheme.typography.headlineLarge,
                        color = cs.onBackground,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.redirect_message, blockedLabel),
                        style = MaterialTheme.typography.bodyLarge,
                        color = cs.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )

                    Spacer(Modifier.height(24.dp))
                    Surface(
                        color = cs.surfaceContainerLow,
                        shape = MaterialTheme.shapes.extraLarge,
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = DateUtils.formatTimerMmSs(displayRemaining),
                                style = TimerTextStyle,
                                color = cs.primary,
                                modifier = Modifier.testTag("redirect_remaining_time"),
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = if (contextParts.isNotEmpty()) {
                                    contextParts.joinToString(" · ")
                                } else {
                                    pomodoroState.mode.label
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = cs.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.testTag("redirect_subject_label"),
                            )
                            Spacer(Modifier.height(12.dp))
                            LinearProgressIndicator(
                                progress = { displayProgress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape),
                                color = cs.primary,
                                trackColor = cs.surfaceContainerHigh,
                            )
                        }
                    }

                    Spacer(Modifier.height(28.dp))
                    Button(
                        onClick = onReturn,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("redirect_return_button"),
                    ) {
                        Text(stringResource(R.string.redirect_action_return))
                    }
                    if (onPauseAndReturn != null && pomodoroState.status == TimerStatus.RUNNING) {
                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = onPauseAndReturn,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("redirect_pause_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Pause,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.size(8.dp))
                            Text("Pausar sessão e voltar")
                        }
                    }
                }
            }
        }
    }
}
