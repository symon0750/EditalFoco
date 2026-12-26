package com.example

import android.app.Application
import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.StudyRepositoryImpl
import com.example.domain.DateUtils
import com.example.domain.ReviewSequenceCalculator
import com.example.domain.ReviewStatus
import com.example.domain.ReviewTask
import com.example.domain.SessionContext
import com.example.domain.SessionMode
import com.example.domain.SessionSourceType
import com.example.domain.SessionStatus
import com.example.domain.StudySession
import com.example.domain.Subject
import com.example.domain.SubjectColorPalette
import com.example.domain.ThemeMode
import com.example.domain.Topic
import com.example.ui.components.CustomColorPickerDialog
import com.example.ui.components.StartSessionSheet
import com.example.ui.components.SubjectColorGridDialog
import com.example.ui.components.TopicReviewDetailSheet
import com.example.ui.components.adaptiveOutlineColor
import com.example.ui.components.contrastingIconColor
import com.example.ui.components.subjectAccentColor
import com.example.ui.components.toRgbInt
import com.example.ui.screens.planner.SubjectFormDialog
import com.example.ui.theme.EditalFocoTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class V51AdjustmentsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context
        get() = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun `CT057 TopicReviewDetailSheet removes Iniciar while preserving existing management actions including Ignorar`() {
        val today = DateUtils.todayEpochDay()
        val subject = Subject(id = 1L, name = "Matemática", colorToken = "#1565C0")
        val topic = Topic(id = 10L, subjectId = 1L, title = "Derivadas", reviewIntervalsCsv = "1,7,28")
        val task = ReviewTask(
            id = 100L,
            topicId = 10L,
            topicTitle = "Derivadas",
            subjectId = 1L,
            subjectName = "Matemática",
            dueDateEpochDay = today,
            stageIndex = 0,
            intervalDays = 1,
            status = ReviewStatus.PENDING,
        )
        var skippedId: Long? = null
        var completedId: Long? = null

        composeRule.setContent {
            EditalFocoTheme {
                TopicReviewDetailSheet(
                    topic = topic,
                    subject = subject,
                    tasks = listOf(task),
                    todayEpochDay = today,
                    onSaveIntervals = {},
                    onScheduleReview = {},
                    onCompleteTask = { completedId = it },
                    onSnoozeTask = { _, _ -> },
                    onSkipTask = { skippedId = it },
                    onDeleteTask = {},
                    onDismiss = {},
                )
            }
        }
        composeRule.waitForIdle()

        // No "Iniciar" button or "Focar neste" action exists in Estudos review detail
        assertTrue(composeRule.onAllNodesWithText("Iniciar").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithContentDescription("Focar neste assunto").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithContentDescription("Focar neste item").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithContentDescription("Focar neste bloco").fetchSemanticsNodes().isEmpty())

        // Existing management actions remain intact (including already-existing Ignorar)
        composeRule.onNodeWithTag("topic_detail_complete_task_100").performScrollTo().performClick()
        assertEquals(100L, completedId)
        assertEquals(1, composeRule.onAllNodesWithContentDescription("Ignorar revisão").fetchSemanticsNodes().size)
        composeRule.onAllNodesWithContentDescription("Ignorar revisão")[0].performClick()
        assertEquals(100L, skippedId)
    }

    @Test
    fun `CT058 StartSessionSheet offers Revisão origin links pending task and completes sequence`() = runTest {
        val db = AppDatabase.build(context, inMemory = true)
        try {
            val repo = StudyRepositoryImpl(db)
            val today = DateUtils.todayEpochDay()
            val subjectId = repo.saveSubject(Subject(name = "História", colorToken = "#2E7D32"))
            val topicId = repo.saveTopic(Topic(subjectId = subjectId, title = "Revolução Francesa", reviewIntervalsCsv = "1,7,28"))
            val initialDraft = ReviewSequenceCalculator.initialDraft("1,7,28", today)!!
            repo.saveSelectedReviews(topicId, listOf(initialDraft))
            val pending = repo.observeReviewTasks().first().filter { it.status == ReviewStatus.PENDING }
            assertEquals(1, pending.size)
            val reviewTask = pending.first()

            var startedCtx: SessionContext? = null
            composeRule.setContent {
                EditalFocoTheme {
                    StartSessionSheet(
                        initialContext = SessionContext(),
                        subjects = listOf(Subject(id = subjectId, name = "História", colorToken = "#2E7D32")),
                        topics = listOf(Topic(id = topicId, subjectId = subjectId, title = "Revolução Francesa")),
                        activityTypes = emptyList(),
                        activeCycleItems = emptyList(),
                        todayScheduleBlocks = emptyList(),
                        pendingReviewTasks = pending,
                        onApplyContext = {},
                        onStartFocus = { startedCtx = it },
                        onDismiss = {},
                    )
                }
            }
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("start_origin_review").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("start_review_item_${reviewTask.id}").assertIsDisplayed()
            assertTrue(composeRule.onAllNodesWithTag("context_schedule_review_checkbox").fetchSemanticsNodes().isEmpty())
            composeRule.onNodeWithTag("context_start_focus_button").assertIsEnabled().performClick()

            val ctx = startedCtx
            assertNotNull(ctx)
            assertEquals(SessionSourceType.REVIEW, ctx!!.sourceType)
            assertEquals(reviewTask.id, ctx.reviewTaskId)
            assertEquals(topicId, ctx.topicId)
            assertFalse(ctx.requestReviewAfterSession)

            // Completing linked FOCUS session finishes task and auto-schedules next stage (stage 1, +7d)
            val now = System.currentTimeMillis()
            repo.recordSessionAndAdvanceIdempotent(
                session = StudySession(
                    sessionUid = "v51-rev-1",
                    subjectId = ctx.subjectId,
                    topicId = ctx.topicId,
                    sourceType = SessionSourceType.REVIEW,
                    reviewTaskId = ctx.reviewTaskId,
                    mode = SessionMode.FOCUS,
                    status = SessionStatus.COMPLETED,
                    startedAtMillis = now - 1_500_000L,
                    endedAtMillis = now,
                    durationSeconds = 1_500,
                    pomodoroCount = 1,
                ),
            )
            val after = repo.observeReviewTasks().first()
            assertEquals(ReviewStatus.COMPLETED, after.first { it.id == reviewTask.id }.status)
            val nextPending = after.single { it.status == ReviewStatus.PENDING }
            assertEquals(1, nextPending.stageIndex)
            assertEquals(7, nextPending.intervalDays)
        } finally {
            db.close()
        }
    }

    @Test
    fun `CT058b StartSessionSheet disables confirmation when Revisão origin has no pending tasks`() {
        composeRule.setContent {
            EditalFocoTheme {
                StartSessionSheet(
                    initialContext = SessionContext(),
                    subjects = emptyList(),
                    topics = emptyList(),
                    activityTypes = emptyList(),
                    activeCycleItems = emptyList(),
                    todayScheduleBlocks = emptyList(),
                    pendingReviewTasks = emptyList(),
                    onApplyContext = {},
                    onStartFocus = {},
                    onDismiss = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("start_origin_review").performClick()
        composeRule.onNodeWithTag("start_review_empty_state").assertIsDisplayed()
        composeRule.onNodeWithTag("context_start_focus_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("context_apply_button").assertIsNotEnabled()
    }

    @Test
    fun `CT059 Color grid shows 24 distinct presets plus 1 custom option with 48dp targets and no hex or names`() {
        assertEquals(24, SubjectColorPalette.presetHexColors.size)
        assertEquals(24, SubjectColorPalette.presetHexColors.toSet().size)

        composeRule.setContent {
            EditalFocoTheme {
                SubjectColorGridDialog(
                    currentToken = SubjectColorPalette.presetHexColors[3],
                    onSelectToken = {},
                    onDismiss = {},
                )
            }
        }
        composeRule.waitForIdle()

        // First and last presets plus custom option meet 48.dp touch targets
        composeRule.onNodeWithTag("color_preset_0").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("color_preset_23").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("color_custom_option").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)

        // No HEX codes or legacy color names displayed in UI
        assertTrue(composeRule.onAllNodesWithText("#", substring = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Azul sereno").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Sálvia").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun `CT060 Custom HSV picker confirms and persists #RRGGBB in Room`() = runTest {
        val db = AppDatabase.build(context, inMemory = true)
        try {
            val repo = StudyRepositoryImpl(db)
            val customRgb = SubjectColorPalette.hsvToRgb(210f, 0.72f, 0.85f)
            val customHex = SubjectColorPalette.rgbToHex(customRgb)
            val roundTrip = SubjectColorPalette.rgbToHsv(customRgb)
            assertEquals(210f, roundTrip[0], 2f)

            var confirmedHex: String? = null
            var dismissed = false
            var showPicker by mutableStateOf(true)

            composeRule.setContent {
                EditalFocoTheme {
                    if (showPicker) {
                        CustomColorPickerDialog(
                            initialRgb = customRgb,
                            onConfirm = {
                                confirmedHex = SubjectColorPalette.rgbToHex(it)
                                showPicker = false
                            },
                            onDismiss = {
                                dismissed = true
                                showPicker = false
                            },
                        )
                    }
                }
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("custom_color_sv_canvas").assertIsDisplayed()
            composeRule.onNodeWithTag("custom_color_hue_slider").assertIsDisplayed()
            composeRule.onNodeWithTag("custom_color_confirm_button").performClick()
            assertEquals(customHex, confirmedHex)
            assertFalse(dismissed)

            val savedId = repo.saveSubject(Subject(name = "Química", colorToken = confirmedHex!!))
            val reloaded = repo.observeSubjects().first().first { it.id == savedId }
            assertEquals(customHex, reloaded.colorToken)
        } finally {
            db.close()
        }
    }

    @Test
    fun `CT060b Canceling color selector preserves previous subject color`() {
        val previousHex = "#3F7CAC"
        var colorToken by mutableStateOf(previousHex)
        var showPicker by mutableStateOf(false)

        composeRule.setContent {
            EditalFocoTheme {
                if (showPicker) {
                    com.example.ui.components.SubjectColorGridDialog(
                        currentToken = colorToken,
                        onSelectToken = {
                            colorToken = it
                            showPicker = false
                        },
                        onDismiss = { showPicker = false },
                    )
                } else {
                    com.example.ui.components.SubjectColorSwatchButton(
                        colorToken = colorToken,
                        onClick = { showPicker = true },
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("subject_color_picker_trigger").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("color_grid_cancel_button").performClick()
        composeRule.waitForIdle()
        assertEquals(previousHex, colorToken)
    }

    @Test
    fun `CT061 Legacy tokens resolve properly and invalid tokens fall back to primary without migration`() {
        var resolvedLight = mapOf<String, Color>()
        var primaryLight = Color.Unspecified
        val tokens = listOf("primary", "tertiary", "secondary", "warning", "error", "invalid_token")

        composeRule.setContent {
            EditalFocoTheme(themeMode = ThemeMode.LIGHT) {
                primaryLight = MaterialTheme.colorScheme.primary
                resolvedLight = tokens.associateWith { subjectAccentColor(it) }
            }
        }
        composeRule.waitForIdle()

        assertEquals(primaryLight, resolvedLight["primary"])
        assertEquals(primaryLight, resolvedLight["invalid_token"])
        assertNotNull(resolvedLight["tertiary"])
        assertNotNull(resolvedLight["secondary"])
        assertNotNull(resolvedLight["warning"])
        assertNotNull(resolvedLight["error"])
        assertEquals("primary", SubjectColorPalette.normalizeColorToken("not-a-color"))
        assertEquals("#1565C0", SubjectColorPalette.normalizeColorToken("#1565c0"))
    }

    @Test
    fun `CT062 Exact #RRGGBB preserved across light and dark themes including very light and very dark with adaptive auxiliary contrast`() {
        val extremeColors = listOf(
            "#FFFFFF", // pure white
            "#FFF9C4", // very light yellow
            "#E8F5E9", // very light green
            "#000000", // pure black
            "#121212", // very dark grey
            "#1A237E", // very dark indigo
        ) + SubjectColorPalette.presetHexColors.take(4)

        var mode by mutableStateOf(ThemeMode.LIGHT)
        val lightResolved = mutableMapOf<String, Color>()
        val darkResolved = mutableMapOf<String, Color>()
        var lightSurface = Color.Unspecified
        var darkSurface = Color.Unspecified

        composeRule.setContent {
            EditalFocoTheme(themeMode = mode) {
                val surf = MaterialTheme.colorScheme.surfaceContainerLowest
                if (mode == ThemeMode.LIGHT) {
                    lightSurface = surf
                    extremeColors.forEach { lightResolved[it] = subjectAccentColor(it) }
                } else {
                    darkSurface = surf
                    extremeColors.forEach { darkResolved[it] = subjectAccentColor(it) }
                }
            }
        }
        composeRule.waitForIdle()

        mode = ThemeMode.DARK
        composeRule.waitForIdle()

        extremeColors.forEach { hex ->
            val expectedRgb = SubjectColorPalette.parseHexRgb(hex)!!
            // Exact #RRGGBB preserved verbatim in BOTH light and dark themes
            assertEquals(expectedRgb, lightResolved[hex]!!.toRgbInt())
            assertEquals(expectedRgb, darkResolved[hex]!!.toRgbInt())

            // Contrasting foreground icon color meets WCAG >= 4.5:1 on every color
            val iconColor = contrastingIconColor(lightResolved[hex]!!)
            assertTrue(
                "Icon contrast too low for $hex",
                SubjectColorPalette.contrastRatio(expectedRgb, iconColor.toRgbInt()) >= 4.5,
            )
        }

        // Auxiliary outline appears specifically when a swatch blends into the theme surface (>= 3:1)
        val whiteOutlineLight = adaptiveOutlineColor(Color(0xFFFFFFFF), lightSurface)
        assertNotNull(whiteOutlineLight)
        assertTrue(
            SubjectColorPalette.contrastRatio(whiteOutlineLight!!.toRgbInt(), lightSurface.toRgbInt()) >= 3.0,
        )
        assertNull(adaptiveOutlineColor(Color(0xFF000000), lightSurface))

        val blackOutlineDark = adaptiveOutlineColor(Color(0xFF000000), darkSurface)
        assertNotNull(blackOutlineDark)
        assertTrue(
            SubjectColorPalette.contrastRatio(blackOutlineDark!!.toRgbInt(), darkSurface.toRgbInt()) >= 3.0,
        )
        assertNull(adaptiveOutlineColor(Color(0xFFFFFFFF), darkSurface))
    }
}
