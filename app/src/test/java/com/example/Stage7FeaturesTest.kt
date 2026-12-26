package com.example

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.blocker.BlockerModeResolver
import com.example.blocker.DnsUpstreamResolver
import com.example.blocker.RedirectScreen
import com.example.data.AppDatabase
import com.example.data.LocalBackupManager
import com.example.data.SettingsDataStore
import com.example.data.StudyRepositoryImpl
import com.example.domain.BlockerEnforcementMode
import com.example.domain.BlockerPermissionStatus
import com.example.domain.DateUtils
import com.example.domain.MetricsPeriod
import com.example.domain.PomodoroConfig
import com.example.domain.PomodoroState
import com.example.domain.SessionContext
import com.example.domain.SessionMode
import com.example.domain.SessionSourceType
import com.example.domain.SessionStatus
import com.example.domain.StudySession
import com.example.domain.Subject
import com.example.domain.TimerStatus
import com.example.domain.Topic
import com.example.ui.screens.BlockerStatusOverview
import com.example.ui.theme.EditalFocoTheme
import java.io.File
import java.net.InetAddress
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class Stage7FeaturesTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repo: StudyRepositoryImpl
    private lateinit var settingsStore: SettingsDataStore
    private lateinit var backupManager: LocalBackupManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = AppDatabase.build(context, inMemory = true)
        repo = StudyRepositoryImpl(db)
        settingsStore = SettingsDataStore(context)
        backupManager = LocalBackupManager(db, settingsStore, context.cacheDir)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun schemaFile(version: Int): File = listOf(
        File("schemas/com.example.data.AppDatabase/$version.json"),
        File("app/schemas/com.example.data.AppDatabase/$version.json"),
    ).first { it.exists() }

    private fun createSchemaFromJson(db: SupportSQLiteDatabase, version: Int) {
        val dbObj = JSONObject(schemaFile(version).readText()).getJSONObject("database")
        val entities = dbObj.getJSONArray("entities")
        val setupQueries = dbObj.getJSONArray("setupQueries")
        for (i in 0 until entities.length()) {
            val entity = entities.getJSONObject(i)
            val tableName = entity.getString("tableName")
            db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", tableName))
            val indices = entity.optJSONArray("indices")
            if (indices != null) {
                for (j in 0 until indices.length()) {
                    val idx = indices.getJSONObject(j)
                    db.execSQL(idx.getString("createSql").replace("\${TABLE_NAME}", tableName))
                }
            }
        }
        for (i in 0 until setupQueries.length()) {
            db.execSQL(setupQueries.getString(i))
        }
        AppDatabase.createPartialIndices(db)
    }

    private fun openMigratedV4(dbFile: File): AppDatabase = Room.databaseBuilder(
        context,
        AppDatabase::class.java,
        dbFile.name,
    )
        .addMigrations(
            AppDatabase.MIGRATION_1_2,
            AppDatabase.MIGRATION_2_3,
            AppDatabase.MIGRATION_3_4,
            AppDatabase.MIGRATION_4_5,
            AppDatabase.MIGRATION_5_6,
        )
        .addCallback(object : RoomDatabase.Callback() {
            override fun onOpen(db: SupportSQLiteDatabase) {
                super.onOpen(db)
                AppDatabase.createPartialIndices(db)
            }
        })
        .allowMainThreadQueries()
        .build()

    private fun assertTableAbsent(sqlite: SupportSQLiteDatabase, table: String) {
        sqlite.query("SELECT name FROM sqlite_master WHERE type='table' AND name=?", arrayOf(table)).use { c ->
            assertFalse("Expected table '$table' to be dropped", c.moveToFirst())
        }
    }

    private fun assertForeignKeyCheckClean(sqlite: SupportSQLiteDatabase) {
        sqlite.query("PRAGMA foreign_key_check").use { c ->
            assertFalse("Expected PRAGMA foreign_key_check to return zero rows", c.moveToFirst())
        }
    }

    private fun hasPartialUniqueIndex(sqlite: SupportSQLiteDatabase): Boolean =
        sqlite.query("PRAGMA index_list('review_tasks')").use { c ->
            var found = false
            while (c.moveToNext()) {
                if (c.getString(c.getColumnIndexOrThrow("name")) == "idx_review_tasks_unique_pending") {
                    found = true
                }
            }
            found
        }

    @Test
    fun `DnsUpstreamResolver filters unusable addresses and falls back to 1_1_1_1`() {
        val candidates = listOf(
            InetAddress.getByName("127.0.0.1"),
            InetAddress.getByName("0.0.0.0"),
            InetAddress.getByName("169.254.1.1"),
            InetAddress.getByName("224.0.0.1"),
            InetAddress.getByName(DnsUpstreamResolver.VPN_DNS_IP),
            InetAddress.getByName("2001:4860:4860::8888"),
            InetAddress.getByName("8.8.8.8"),
            InetAddress.getByName("8.8.8.8"),
            InetAddress.getByName("9.9.9.9"),
        )
        assertEquals(listOf("8.8.8.8", "9.9.9.9"), DnsUpstreamResolver.filterUsableIpv4Servers(candidates).map { it.hostAddress })
        val fallback = DnsUpstreamResolver.selectUpstreams(listOf(InetAddress.getByName("127.0.0.1"), InetAddress.getByName("::1")))
        assertEquals(listOf(DnsUpstreamResolver.FALLBACK_DNS_IP), fallback.map { it.hostAddress })
    }

    @Test
    fun `BlockerModeResolver handles OFF DNS_ONLY WARNING_ONLY REDIRECT_ACTIVE and otherVpnActive`() {
        assertEquals(BlockerEnforcementMode.OFF, BlockerModeResolver.resolve(false, false, false, false, false, false, false))
        assertEquals(BlockerEnforcementMode.DNS_ONLY, BlockerModeResolver.resolve(false, false, true, false, false, true, false))
        assertEquals(BlockerEnforcementMode.OFF, BlockerModeResolver.resolve(false, false, true, false, false, true, true))
        assertEquals(BlockerEnforcementMode.DNS_ONLY, BlockerModeResolver.resolve(true, true, true, true, false, true, false))
        assertEquals(BlockerEnforcementMode.WARNING_ONLY, BlockerModeResolver.resolve(true, false, false, true, true, false, false))
        assertEquals(BlockerEnforcementMode.REDIRECT_ACTIVE, BlockerModeResolver.resolve(true, true, false, true, true, false, false))
    }

    @Test
    fun `CT042a real v2 schema migrates through v3 to v4 preserving data FKs and partial index`() = runTest {
        val dbFile = context.getDatabasePath("migration_v2_v4_test.db")
        dbFile.parentFile?.mkdirs()
        if (dbFile.exists()) dbFile.delete()

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(2) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        createSchemaFromJson(db, 2)
                        db.execSQL("INSERT INTO exams (id, name, notes, is_archived) VALUES (1, 'TCU', '', 0)")
                        db.execSQL("INSERT INTO subjects (id, name, name_key, color_token, default_weight, is_archived) VALUES (10, 'Direito', 'direito', 'primary', 5, 1)")
                        db.execSQL("INSERT INTO topics (id, subject_id, title, status, notes, sort_order) VALUES (20, 10, 'Atos', 'NOT_STARTED', '', 0)")
                        db.execSQL("INSERT INTO study_cycles (id, name, exam_id, is_active, current_index, completed_laps) VALUES (30, 'Ciclo A', 1, 1, 0, 2)")
                        db.execSQL("INSERT INTO weekly_schedules (id, name, exam_id, is_active) VALUES (40, 'Agenda A', 1, 1)")
                        db.execSQL("INSERT INTO schedule_blocks (id, schedule_id, day_of_week, subject_id, start_time_minutes, target_minutes, sort_order) VALUES (50, 40, 1, 10, 480, 60, 0)")
                        db.execSQL("INSERT INTO review_tasks (id, topic_id, subject_id, due_date_epoch_day, stage_index, interval_days, status, rationale) VALUES (60, 20, 10, 20500, 0, 1, 'PENDING', 'D+1')")
                        db.execSQL("INSERT INTO study_sessions (id, subject_id, topic_id, source_type, mode, status, started_at_millis, ended_at_millis, duration_seconds, pomodoro_count, notes, session_uid, pending_post_summary) VALUES (70, 10, 20, 'FREE', 'FOCUS', 'MANUAL', 1000, 2800000, 1800, 0, 'legacy manual', 'uid-v2-1', 0)")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build(),
        )
        helper.writableDatabase.close()
        helper.close()

        val migrated = openMigratedV4(dbFile)
        try {
            val sqlite = migrated.openHelper.writableDatabase
            sqlite.execSQL("PRAGMA foreign_keys = ON")
            assertForeignKeyCheckClean(sqlite)
            listOf("exams", "exam_subjects", "review_profiles").forEach { assertTableAbsent(sqlite, it) }
            assertTrue(hasPartialUniqueIndex(sqlite))

            val subjects = migrated.subjectDao().observeSubjectsWithStats(includeArchived = true).first()
            assertEquals(1, subjects.size)
            assertEquals(10L, subjects.single().id)
            assertTrue(subjects.single().isArchived)

            assertEquals(30L, migrated.cycleDao().observeCycles().first().single().id)
            assertEquals(40L, migrated.scheduleDao().observeSchedules().first().single().id)
            assertEquals(60L, migrated.reviewDao().observeTasks().first().single().id)
            val sessions = migrated.sessionDao().observeSessionsAll().first()
            assertEquals(70L, sessions.single().id)
            assertEquals("MANUAL", sessions.single().status.name)
        } finally {
            migrated.close()
            dbFile.delete()
        }
    }

    @Test
    fun `CT042b real v3 schema migrates to v4 preserving IDs FKs is_archived topic_id and AUTOINCREMENT`() = runTest {
        val dbFile = context.getDatabasePath("migration_v3_v4_test.db")
        dbFile.parentFile?.mkdirs()
        if (dbFile.exists()) dbFile.delete()

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                    override fun onConfigure(db: SupportSQLiteDatabase) {
                        db.setForeignKeyConstraintsEnabled(true)
                    }
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        createSchemaFromJson(db, 3)
                        db.execSQL("INSERT INTO review_profiles (id, name, mode, intervals_csv, weight_multipliers_json, compress_near_exam, use_subject_weight, use_exam_proximity, is_default) VALUES (1, 'Padrão', 'HYBRID_AUTO', '1,7,30', '{}', 1, 1, 1, 1)")
                        db.execSQL("INSERT INTO exams (id, name, board, is_primary, notes, is_archived) VALUES (5, 'PF', 'CEBRASPE', 1, '', 0)")
                        db.execSQL("INSERT INTO subjects (id, name, name_key, color_token, default_weight, default_review_profile_id, is_archived) VALUES (11, 'Penal', 'penal', 'primary', 5, 1, 0)")
                        db.execSQL("INSERT INTO exam_subjects (exam_id, subject_id, weight, review_profile_id) VALUES (5, 11, 5, 1)")
                        db.execSQL("INSERT INTO topics (id, subject_id, title, status, notes, sort_order, is_archived) VALUES (21, 11, 'Crimes', 'IN_PROGRESS', 'Nota', 0, 1)")
                        db.execSQL("INSERT INTO activity_types (id, name, name_key, icon_name, is_default, is_active) VALUES (31, 'Questões', 'questoes', 'quiz', 1, 1)")
                        db.execSQL("INSERT INTO study_cycles (id, name, exam_id, is_active, current_index, completed_laps) VALUES (41, 'Ciclo PF', 5, 1, 0, 1)")
                        db.execSQL("INSERT INTO cycle_items (id, cycle_id, subject_id, target_minutes, accumulated_minutes, sort_order) VALUES (51, 41, 11, 60, 25, 0)")
                        db.execSQL("INSERT INTO weekly_schedules (id, name, exam_id, is_active) VALUES (61, 'Agenda PF', 5, 1)")
                        db.execSQL("INSERT INTO schedule_blocks (id, schedule_id, day_of_week, subject_id, topic_id, start_time_minutes, target_minutes, sort_order) VALUES (71, 61, 2, 11, 21, 540, 50, 0)")
                        db.execSQL("INSERT INTO study_sessions (id, subject_id, topic_id, activity_type_id, source_type, cycle_item_id, schedule_block_id, review_task_id, mode, status, started_at_millis, ended_at_millis, duration_seconds, pomodoro_count, notes, session_uid, pending_post_summary) VALUES (81, 11, 21, 31, 'CYCLE', 51, 71, NULL, 'FOCUS', 'COMPLETED', 10000, 1510000, 1500, 1, 'ok', 'uid-v3-81', 1)")
                        db.execSQL("INSERT INTO review_tasks (id, topic_id, subject_id, due_date_epoch_day, stage_index, interval_days, status, rationale, source_session_id, profile_id) VALUES (91, 21, 11, 20600, 0, 1, 'PENDING', 'D+1', 81, 1)")
                        db.execSQL("INSERT INTO block_rules (id, target_type, identifier, display_label, is_enabled) VALUES (101, 'WEBSITE_DOMAIN', 'instagram.com', 'Instagram', 1)")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build(),
        )
        helper.writableDatabase.close()
        helper.close()

        val migrated = openMigratedV4(dbFile)
        try {
            val sqlite = migrated.openHelper.writableDatabase
            sqlite.execSQL("PRAGMA foreign_keys = ON")
            assertForeignKeyCheckClean(sqlite)
            listOf("exams", "exam_subjects", "review_profiles").forEach { assertTableAbsent(sqlite, it) }
            assertTrue(hasPartialUniqueIndex(sqlite))

            // Verify preserved values including is_archived on topic and topic_id on schedule_blocks
            sqlite.query("SELECT is_archived FROM topics WHERE id = 21").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(1, c.getInt(0))
            }
            sqlite.query("SELECT topic_id FROM schedule_blocks WHERE id = 71").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(21L, c.getLong(0))
            }
            sqlite.query("SELECT source_session_id FROM review_tasks WHERE id = 91").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(81L, c.getLong(0))
            }

            // Partial unique index rejects duplicate PENDING review on same (topic_id, due_date_epoch_day)
            val dupErr = runCatching {
                sqlite.execSQL("INSERT INTO review_tasks (topic_id, subject_id, due_date_epoch_day, stage_index, interval_days, status, rationale) VALUES (21, 11, 20600, 1, 7, 'PENDING', 'dup')")
            }.exceptionOrNull()
            assertTrue(dupErr is SQLiteConstraintException)

            // Verify AUTOINCREMENT continues cleanly after max IDs
            val newSubId = StudyRepositoryImpl(migrated).saveSubject(Subject(name = "Novo"))
            assertTrue(newSubId > 11L)
        } finally {
            migrated.close()
            dbFile.delete()
        }
    }

    @Test
    fun `CT043 backup v4 export is clean and imports legacy v3 JSON without removed fields`() = runTest {
        val v3Json = JSONObject().apply {
            put("schemaVersion", 3)
            put("exportedAtMillis", System.currentTimeMillis())
            put("settings", JSONObject().apply {
                put("focusMinutes", 35)
                put("shortBreakMinutes", 7)
                put("longBreakMinutes", 20)
                put("cyclesBeforeLongBreak", 4)
                put("dailyGoalPomodoros", 5)
                put("interruptedMinSeconds", 60)
                put("keepScreenOn", true)
                put("keepBlockerOnBreak", true)
                put("themeMode", "DARK")
                put("defaultPlanningMode", "WEEKLY_SCHEDULE")
                put("defaultExamWeight", 5)
                put("defaultWeightMultipliersJson", "{}")
                put("defaultReviewIntervalsCsv", "1,5,15")
                put("autoEnableBlockerOnFocus", true)
            })
            put("tables", JSONObject().apply {
                put("exams", JSONArray().put(JSONObject().put("id", 1).put("name", "Legacy Exam")))
                put("exam_subjects", JSONArray())
                put("review_profiles", JSONArray().put(JSONObject().put("id", 1).put("name", "Legacy Profile")))
                put("subjects", JSONArray().put(JSONObject().put("id", 10).put("name", "Auditoria").put("name_key", "auditoria").put("color_token", "primary").put("default_weight", 5).put("is_archived", 0)))
                put("topics", JSONArray().put(JSONObject().put("id", 20).put("subject_id", 10).put("title", "Amostragem").put("status", "IN_PROGRESS").put("notes", "").put("sort_order", 0).put("is_archived", 0)))
                put("activity_types", JSONArray().put(JSONObject().put("id", 30).put("name", "Questões").put("name_key", "questoes").put("icon_name", "quiz").put("is_default", 1).put("is_active", 1)))
                put("study_cycles", JSONArray())
                put("cycle_items", JSONArray())
                put("weekly_schedules", JSONArray())
                put("schedule_blocks", JSONArray())
                put("review_tasks", JSONArray())
                put("study_sessions", JSONArray().put(
                    JSONObject().put("id", 40).put("subject_id", 10).put("topic_id", 20).put("activity_type_id", 30)
                        .put("source_type", "FREE").put("mode", "FOCUS").put("status", "COMPLETED")
                        .put("started_at_millis", System.currentTimeMillis() - 1_500_000L)
                        .put("ended_at_millis", System.currentTimeMillis())
                        .put("duration_seconds", 1500).put("pomodoro_count", 1).put("notes", "Restaurado v3")
                        .put("session_uid", "uid-v3-import").put("pending_post_summary", 0),
                ))
                put("block_rules", JSONArray())
            })
        }.toString()

        // Invalid JSON / unsupported schemaVersion must fail cleanly
        assertNotNull(runCatching { backupManager.importFromStream { "{not-valid".byteInputStream(Charsets.UTF_8) } }.exceptionOrNull())
        assertNotNull(runCatching { backupManager.importFromStream { """{"schemaVersion":99,"tables":{}}""".byteInputStream(Charsets.UTF_8) } }.exceptionOrNull())

        val summary = backupManager.importFromStream { v3Json.byteInputStream(Charsets.UTF_8) }
        assertEquals(1, summary.subjectsCount)
        assertEquals(1, summary.topicsCount)
        assertEquals(1, summary.sessionsCount)
        assertEquals("Restaurado v3", repo.observeSessions().first().single().notes)
        val restoredSettings = settingsStore.getSettingsSync()
        assertEquals(35, restoredSettings.pomodoro.focusMinutes)
        assertEquals("1,5", repo.observeAllTopics().first().single().reviewIntervalsCsv)

        val exportFile = File(context.cacheDir, "ct043_export_v5.json")
        val exportedV5 = try {
            exportFile.outputStream().use { backupManager.exportToStream(it) }
            exportFile.readText(Charsets.UTF_8)
        } finally {
            exportFile.delete()
        }
        val parsed = JSONObject(exportedV5)
        assertEquals(5, parsed.getInt("schemaVersion"))
        val tables = parsed.getJSONObject("tables")
        assertFalse(tables.has("exams"))
        assertFalse(tables.has("exam_subjects"))
        assertFalse(tables.has("review_profiles"))
        val settingsObj = parsed.getJSONObject("settings")
        assertFalse(settingsObj.has("defaultPlanningMode"))
        assertFalse(settingsObj.has("defaultExamWeight"))
        assertFalse(settingsObj.has("defaultWeightMultipliersJson"))
        assertFalse(settingsObj.has("defaultReviewIntervalsCsv"))
    }

    @Test
    fun `CT046 RN016 streak counts COMPLETED and INTERRUPTED focus only and excludes breaks and MANUAL`() = runTest {
        val subId = repo.saveSubject(Subject(name = "Estatística"))
        val today = DateUtils.todayEpochDay()

        suspend fun insert(dayOffset: Long, mode: SessionMode, status: SessionStatus, uid: String) {
            val start = DateUtils.combineDateAndTimeMillis(today + dayOffset, 10 * 60)
            repo.recordSessionAndAdvanceIdempotent(
                StudySession(
                    subjectId = subId,
                    sourceType = SessionSourceType.FREE,
                    mode = mode,
                    status = status,
                    startedAtMillis = start,
                    endedAtMillis = start + 600_000L,
                    durationSeconds = 600,
                    pomodoroCount = if (mode == SessionMode.FOCUS && status == SessionStatus.COMPLETED) 1 else 0,
                    sessionUid = uid,
                ),
            )
        }

        // Yesterday INTERRUPTED counts, day-2 COMPLETED counts, day-3 only SHORT_BREAK/MANUAL excluded
        insert(-1, SessionMode.FOCUS, SessionStatus.INTERRUPTED, "s-yest")
        insert(-2, SessionMode.FOCUS, SessionStatus.COMPLETED, "s-d2")
        insert(-3, SessionMode.SHORT_BREAK, SessionStatus.COMPLETED, "s-d3-break")
        insert(-3, SessionMode.FOCUS, SessionStatus.MANUAL, "s-d3-manual")

        // Streak is 2 (yesterday + day-2) even when selected period is TODAY
        val todayMetrics = repo.computeMetrics(MetricsPeriod.TODAY)
        val allMetrics = repo.computeMetrics(MetricsPeriod.ALL)
        assertEquals(2, todayMetrics.currentStreakDays)
        assertEquals(2, allMetrics.currentStreakDays)
    }

    @Test
    fun `SettingsDataStore persists RF018 keepScreenOn and keepBlockerOnBreak and restores defaults`() = runTest {
        val custom = PomodoroConfig(
            focusMinutes = 50,
            shortBreakMinutes = 10,
            longBreakMinutes = 20,
            cyclesBeforeLongBreak = 3,
            dailyGoalPomodoros = 6,
            interruptedMinSeconds = 90,
            keepScreenOn = true,
            keepBlockerOnBreak = true,
        )
        settingsStore.updatePomodoroConfig(custom)
        val loaded = settingsStore.getSettingsSync().pomodoro
        assertTrue(loaded.keepScreenOn)
        assertTrue(loaded.keepBlockerOnBreak)
        assertEquals(50, loaded.focusMinutes)

        settingsStore.restoreSuggestedDefaults()
        val reset = settingsStore.getSettingsSync().pomodoro
        assertFalse(reset.keepScreenOn)
        assertFalse(reset.keepBlockerOnBreak)
        assertEquals(25, reset.focusMinutes)
    }

    @Test
    fun `RedirectScreen shows live remaining time subject label and pause button while RUNNING`() {
        var pausedClicked = false
        composeRule.setContent {
            EditalFocoTheme {
                RedirectScreen(
                    blockedLabel = "Instagram",
                    pomodoroState = PomodoroState(
                        status = TimerStatus.RUNNING,
                        mode = SessionMode.FOCUS,
                        remainingMillis = 12 * 60_000L + 34_000L,
                        totalMillis = 25 * 60_000L,
                        context = SessionContext(subjectName = "Direito Constitucional", topicTitle = "Art. 5º"),
                    ),
                    onReturn = {},
                    onPauseAndReturn = { pausedClicked = true },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("redirect_remaining_time").assertIsDisplayed().assertTextContains("12:34")
        composeRule.onNodeWithTag("redirect_subject_label").assertIsDisplayed().assertTextContains("Direito Constitucional", substring = true)
        composeRule.onNodeWithTag("redirect_pause_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertTrue(pausedClicked)
    }

    @Test
    fun `BlockerStatusOverview renders DNS_ONLY active DNS servers and other VPN warning`() {
        composeRule.setContent {
            EditalFocoTheme {
                BlockerStatusOverview(
                    status = BlockerPermissionStatus(
                        enforcementMode = BlockerEnforcementMode.DNS_ONLY,
                        activeDnsServers = listOf("8.8.8.8", "1.0.0.1"),
                        otherVpnActive = true,
                    ),
                    autoEnableBlockerOnFocus = false,
                    onToggleAutoEnable = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("blocker_enforcement_mode_label").assertIsDisplayed().assertTextContains(BlockerEnforcementMode.DNS_ONLY.label, substring = true)
        composeRule.onNodeWithTag("blocker_active_dns_servers").assertIsDisplayed().assertTextContains("8.8.8.8, 1.0.0.1", substring = true)
        composeRule.onNodeWithTag("blocker_other_vpn_warning").assertIsDisplayed()
    }
}
