package com.example

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.LocalBackupManager
import com.example.data.SettingsDataStore
import com.example.data.StudyRepositoryImpl
import com.example.data.editalFocoDataStore
import com.example.domain.DateUtils
import com.example.domain.ReviewMigrationState
import com.example.domain.ReviewSequenceCalculator
import com.example.domain.ReviewStatus
import com.example.domain.SessionMode
import com.example.domain.SessionSourceType
import com.example.domain.SessionStatus
import com.example.domain.StudySession
import com.example.domain.Subject
import com.example.domain.Topic
import com.example.ui.components.ReviewIntervalsGrid
import com.example.ui.components.ReviewMigrationGate
import com.example.ui.components.SimpleReviewSheet
import com.example.ui.theme.EditalFocoTheme
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class ReviewV5Test {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repo: StudyRepositoryImpl
    private lateinit var settingsStore: SettingsDataStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = AppDatabase.build(context, inMemory = true)
        repo = StudyRepositoryImpl(db)
        settingsStore = SettingsDataStore(context)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun schemaFile(version: Int): File = listOf(
        File("schemas/com.example.data.AppDatabase/$version.json"),
        File("app/schemas/com.example.data.AppDatabase/$version.json"),
    ).first { it.exists() }

    private fun createSchemaFromJson(sqlite: SupportSQLiteDatabase, version: Int) {
        val dbObj = JSONObject(schemaFile(version).readText()).getJSONObject("database")
        val entities = dbObj.getJSONArray("entities")
        val setupQueries = dbObj.getJSONArray("setupQueries")
        for (i in 0 until entities.length()) {
            val entity = entities.getJSONObject(i)
            val tableName = entity.getString("tableName")
            sqlite.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", tableName))
            val indices = entity.optJSONArray("indices")
            if (indices != null) {
                for (j in 0 until indices.length()) {
                    val idx = indices.getJSONObject(j)
                    sqlite.execSQL(idx.getString("createSql").replace("\${TABLE_NAME}", tableName))
                }
            }
        }
        for (i in 0 until setupQueries.length()) {
            sqlite.execSQL(setupQueries.getString(i))
        }
        AppDatabase.createPartialIndices(sqlite)
    }

    @Test
    fun `CT047 ReviewIntervalsGrid renders all 12 fixed options and toggles arbitrary combinations`() {
        var selected by mutableStateOf(emptySet<Int>())
        composeRule.setContent {
            EditalFocoTheme {
                ReviewIntervalsGrid(
                    selectedIntervals = selected,
                    onToggleInterval = { days ->
                        selected = if (days in selected) selected - days else selected + days
                    },
                )
            }
        }
        composeRule.waitForIdle()
        ReviewSequenceCalculator.OPTIONS.forEach { days ->
            composeRule.onNodeWithTag("interval_option_$days").assertIsDisplayed()
        }
        assertTrue(composeRule.onAllNodesWithTag("reviews_intervals_input").fetchSemanticsNodes().isEmpty())

        listOf(1, 7, 28, 60).forEach { days ->
            composeRule.onNodeWithTag("interval_option_$days").performClick()
        }
        composeRule.waitForIdle()
        assertEquals(setOf(1, 7, 28, 60), selected)

        composeRule.onNodeWithTag("interval_option_7").performClick()
        composeRule.onNodeWithTag("interval_option_14").performClick()
        composeRule.waitForIdle()
        assertEquals(setOf(1, 14, 28, 60), selected)
    }

    @Test
    fun `CT048 per-topic intervals are strictly independent across same and different subjects`() = runTest {
        val mathId = repo.saveSubject(Subject(name = "Matemática"))
        val ptId = repo.saveSubject(Subject(name = "Português"))
        val multId = repo.saveTopic(Topic(subjectId = mathId, title = "Multiplicação"))
        val divId = repo.saveTopic(Topic(subjectId = mathId, title = "Divisão"))
        val interpId = repo.saveTopic(Topic(subjectId = ptId, title = "Interpretação"))

        // CT054: new topics start empty
        assertTrue(repo.observeAllTopics().first().all { it.reviewIntervalsCsv.isEmpty() })

        repo.updateTopicReviewIntervals(multId, listOf(60, 1, 28, 7))
        repo.updateTopicReviewIntervals(divId, listOf(30, 3, 1, 7))
        repo.updateTopicReviewIntervals(interpId, listOf(14, 1, 7))

        val topics = repo.observeAllTopics().first().associateBy { it.id }
        assertEquals("1,7,28,60", topics[multId]!!.reviewIntervalsCsv)
        assertEquals("1,3,7,30", topics[divId]!!.reviewIntervalsCsv)
        assertEquals("1,7,14", topics[interpId]!!.reviewIntervalsCsv)
    }

    @Test
    fun `CT049 CT052 auto next review schedules stage plus 1 atomically and replay does not duplicate`() = runTest {
        val subId = repo.saveSubject(Subject(name = "Direito Constitucional"))
        val topicId = repo.saveTopic(Topic(subjectId = subId, title = "Direitos Fundamentais"))
        repo.updateTopicReviewIntervals(topicId, listOf(1, 7, 28))

        val today = DateUtils.todayEpochDay()
        val initial = ReviewSequenceCalculator.initialDraft("1,7,28", today)!!
        assertEquals(0, initial.stageIndex)
        repo.saveSelectedReviews(topicId, listOf(initial))

        val firstTask = repo.observeReviewTasks().first().single()
        assertEquals(0, firstTask.stageIndex)
        assertEquals(today + 1, firstTask.dueDateEpochDay)

        // Complete via natural Focus COMPLETED with replay
        val now = System.currentTimeMillis()
        val session = StudySession(
            subjectId = subId,
            topicId = topicId,
            sourceType = SessionSourceType.REVIEW,
            reviewTaskId = firstTask.id,
            mode = SessionMode.FOCUS,
            status = SessionStatus.COMPLETED,
            startedAtMillis = now - 1_500_000L,
            endedAtMillis = now,
            durationSeconds = 1_500,
            pomodoroCount = 1,
            sessionUid = "uid-v5-auto-1",
        )
        assertFalse(repo.recordSessionAndAdvanceIdempotent(session).alreadyRecorded)
        assertTrue(repo.recordSessionAndAdvanceIdempotent(session).alreadyRecorded)

        val tasksAfterFirst = repo.observeReviewTasks().first()
        assertEquals(2, tasksAfterFirst.size)
        val completed = tasksAfterFirst.single { it.id == firstTask.id }
        val next = tasksAfterFirst.single { it.status == ReviewStatus.PENDING }
        assertEquals(ReviewStatus.COMPLETED, completed.status)
        assertEquals(1, next.stageIndex)
        assertEquals(7, next.intervalDays)
        assertEquals(DateUtils.todayEpochDay(now) + 7, next.dueDateEpochDay)

        // Complete second manually -> creates stage 2 (D+28)
        repo.completeReviewTask(next.id)
        val tasksAfterSecond = repo.observeReviewTasks().first()
        assertEquals(3, tasksAfterSecond.size)
        val third = tasksAfterSecond.single { it.status == ReviewStatus.PENDING }
        assertEquals(2, third.stageIndex)
        assertEquals(28, third.intervalDays)
    }

    @Test
    fun `CT053 CT054 clearing intervals keeps pending intact and completes without creating next review`() = runTest {
        val subId = repo.saveSubject(Subject(name = "Matemática"))
        val topicId = repo.saveTopic(Topic(subjectId = subId, title = "Funções"))
        val today = DateUtils.todayEpochDay()

        // Substitution, reduction, expansion preserving stage_index & pending due date
        repo.updateTopicReviewIntervals(topicId, listOf(1, 7, 28, 60))
        repo.saveSelectedReviews(topicId, listOf(ReviewSequenceCalculator.initialDraft("1,7,28,60", today)!!))
        val stage0 = repo.observeReviewTasks().first().single()

        // Change list to [3,10,30,90] while stage0 is PENDING
        repo.updateTopicReviewIntervals(topicId, listOf(3, 10, 30, 90))
        assertEquals(today + 1, repo.observeReviewTasks().first().single().dueDateEpochDay)
        repo.completeReviewTask(stage0.id)

        val stage1 = repo.observeReviewTasks().first().single { it.status == ReviewStatus.PENDING }
        assertEquals(1, stage1.stageIndex)
        assertEquals(10, stage1.intervalDays)

        // Reduce list to [1,30] while stage1 is PENDING -> next is stage2 with L.last()=30
        repo.updateTopicReviewIntervals(topicId, listOf(1, 30))
        repo.completeReviewTask(stage1.id)
        val stage2 = repo.observeReviewTasks().first().single { it.status == ReviewStatus.PENDING }
        assertEquals(2, stage2.stageIndex)
        assertEquals(30, stage2.intervalDays)

        // Expand list to [1,3,7,14,30,60] while stage2 is PENDING -> next is stage3 with L[3]=14
        repo.updateTopicReviewIntervals(topicId, listOf(1, 3, 7, 14, 30, 60))
        repo.completeReviewTask(stage2.id)
        val stage3 = repo.observeReviewTasks().first().single { it.status == ReviewStatus.PENDING }
        assertEquals(3, stage3.stageIndex)
        assertEquals(14, stage3.intervalDays)

        // CT054: Clear ALL intervals while stage3 is PENDING -> stays intact, no next created on completion
        repo.updateTopicReviewIntervals(topicId, emptyList())
        val stillPending = repo.observeReviewTasks().first().single { it.status == ReviewStatus.PENDING }
        assertEquals(stage3.id, stillPending.id)
        assertEquals(stage3.dueDateEpochDay, stillPending.dueDateEpochDay)

        repo.completeReviewTask(stage3.id)
        val allAfterClear = repo.observeReviewTasks().first()
        assertEquals(4, allAfterClear.size)
        assertTrue(allAfterClear.all { it.status == ReviewStatus.COMPLETED })
        assertNull(allAfterClear.firstOrNull { it.status == ReviewStatus.PENDING })
    }

    @Test
    fun `CT054 SimpleReviewSheet presents 4x3 grid for unconfigured topic and saves intervals plus stage 0`() {
        val subject = Subject(id = 1L, name = "Física")
        val topic = Topic(id = 10L, subjectId = 1L, title = "Cinemática", reviewIntervalsCsv = "")
        var savedIntervals: List<Int>? = null
        var savedStage: Int? = null
        var savedCount = 0

        composeRule.setContent {
            EditalFocoTheme {
                SimpleReviewSheet(
                    subjects = listOf(subject),
                    topics = listOf(topic),
                    existingTasks = emptyList(),
                    initialSubjectId = 1L,
                    initialTopicId = 10L,
                    onSaveTopicIntervals = { _, intervals -> savedIntervals = intervals },
                    onConfirmSave = { _, drafts ->
                        savedCount = drafts.size
                        savedStage = drafts.firstOrNull()?.stageIndex
                    },
                    onDismiss = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("review_intervals_grid").assertIsDisplayed()
        composeRule.onNodeWithTag("interval_option_3").performScrollTo().performClick()
        composeRule.onNodeWithTag("interval_option_10").performScrollTo().performClick()
        composeRule.onNodeWithTag("simple_review_save_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals(setOf(3, 10), savedIntervals?.toSet())
        assertEquals(1, savedCount)
        assertEquals(0, savedStage)
    }

    @Test
    fun `CT055 CT056 MIGRATION_4_5 backfills with fallback and resumes idempotently without overwriting custom topics`() = runTest {
        val dbFile = context.getDatabasePath("migration_v4_v5_test.db")
        dbFile.parentFile?.mkdirs()
        if (dbFile.exists()) dbFile.delete()

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(4) {
                    override fun onCreate(sqlite: SupportSQLiteDatabase) {
                        createSchemaFromJson(sqlite, 4)
                        sqlite.execSQL("INSERT INTO subjects (id, name, name_key, color_token, is_archived) VALUES (1, 'Mat', 'mat', 'primary', 0)")
                        sqlite.execSQL("INSERT INTO topics (id, subject_id, title, status, notes, sort_order, is_archived) VALUES (10, 1, 'A', 'NOT_STARTED', '', 0, 0)")
                        sqlite.execSQL("INSERT INTO topics (id, subject_id, title, status, notes, sort_order, is_archived) VALUES (11, 1, 'B', 'NOT_STARTED', '', 1, 0)")
                    }
                    override fun onUpgrade(sqlite: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build(),
        )
        helper.writableDatabase.close()
        helper.close()

        val migrated = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.name)
            .addMigrations(AppDatabase.MIGRATION_4_5, AppDatabase.MIGRATION_5_6)
            .addCallback(object : RoomDatabase.Callback() {
                override fun onOpen(sqlite: SupportSQLiteDatabase) {
                    super.onOpen(sqlite)
                    AppDatabase.createPartialIndices(sqlite)
                }
            })
            .allowMainThreadQueries()
            .build()
        try {
            // Invalid legacy global "2,15" -> must apply fallback "1,7,28,60"
            context.editalFocoDataStore.edit {
                it[stringPreferencesKey("default_review_intervals_csv")] = "2,15"
                it[booleanPreferencesKey("v5_topic_intervals_migrated")] = false
            }
            AppDatabase.runV5ReviewIntervalsBackfill(migrated, settingsStore)
            assertTrue(settingsStore.isV5TopicIntervalsMigrated())
            val afterFirst = migrated.topicDao().observeAll().first().associateBy { it.id }
            assertEquals("1,7,28,60", afterFirst[10L]!!.reviewIntervalsCsv)
            assertEquals("1,7,28,60", afterFirst[11L]!!.reviewIntervalsCsv)

            // Simulate crash post-commit / pre-flag: user already customized topic 10 to "3,10", topic 11 empty
            migrated.topicDao().updateReviewIntervals(10L, "3,10")
            migrated.topicDao().updateReviewIntervals(11L, "")
            context.editalFocoDataStore.edit {
                it[stringPreferencesKey("default_review_intervals_csv")] = "1,7,15,30,60"
                it[booleanPreferencesKey("v5_topic_intervals_migrated")] = false
            }
            AppDatabase.runV5ReviewIntervalsBackfill(migrated, settingsStore)
            assertTrue(settingsStore.isV5TopicIntervalsMigrated())
            val afterResume = migrated.topicDao().observeAll().first().associateBy { it.id }
            assertEquals("3,10", afterResume[10L]!!.reviewIntervalsCsv)
            assertEquals("1,7,30,60", afterResume[11L]!!.reviewIntervalsCsv)
        } finally {
            migrated.close()
            dbFile.delete()
        }

        // Verify v4 backup import with invalid legacy global applies fallback "1,7,28,60"
        val backupManager = LocalBackupManager(db, settingsStore, context.cacheDir)
        val v4Json = JSONObject().apply {
            put("schemaVersion", 4)
            put("settings", JSONObject().put("defaultReviewIntervalsCsv", "2,15"))
            put("tables", JSONObject().apply {
                put("subjects", JSONArray().put(JSONObject().put("id", 1).put("name", "Mat").put("name_key", "mat").put("color_token", "primary").put("is_archived", 0)))
                put("topics", JSONArray().put(JSONObject().put("id", 2).put("subject_id", 1).put("title", "Álgebra").put("status", "NOT_STARTED").put("notes", "").put("sort_order", 0).put("is_archived", 0)))
            })
        }.toString()
        backupManager.importFromStream { v4Json.byteInputStream(Charsets.UTF_8) }
        assertEquals("1,7,28,60", repo.observeAllTopics().first().single().reviewIntervalsCsv)
    }

    @Test
    fun `CT056 ReviewMigrationGate blocks dependent content during PENDING and FAILED states`() {
        var gateState by mutableStateOf(ReviewMigrationState.PENDING)
        var retried = false
        composeRule.setContent {
            EditalFocoTheme {
                ReviewMigrationGate(
                    state = gateState,
                    onRetry = {
                        retried = true
                        gateState = ReviewMigrationState.COMPLETED
                    },
                ) {
                    ReviewIntervalsGrid(selectedIntervals = emptySet(), onToggleInterval = {})
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("review_migration_loading").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("review_intervals_grid").fetchSemanticsNodes().isEmpty())

        gateState = ReviewMigrationState.FAILED
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("review_migration_error").assertIsDisplayed()
        composeRule.onNodeWithTag("review_migration_retry_button").performClick()
        composeRule.waitForIdle()
        assertTrue(retried)
        composeRule.onNodeWithTag("review_intervals_grid").assertIsDisplayed()
    }
}
