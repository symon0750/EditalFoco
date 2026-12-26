package com.example

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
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
import com.example.domain.SessionMode
import com.example.domain.SessionSourceType
import com.example.domain.SessionStatus
import com.example.domain.StudySession
import com.example.domain.Subject
import com.example.domain.Topic
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class P6PendingSummaryIndexTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repo: StudyRepositoryImpl

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = AppDatabase.build(context, inMemory = true)
        repo = StudyRepositoryImpl(db)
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
    }

    private fun indexNamesOn(sqlite: SupportSQLiteDatabase, table: String): Set<String> =
        buildSet {
            sqlite.query("PRAGMA index_list('$table')").use { c ->
                val nameCol = c.getColumnIndexOrThrow("name")
                while (c.moveToNext()) add(c.getString(nameCol))
            }
        }

    private fun pendingSummaryQuery(): String =
        """
        SELECT ss.id, ss.subject_id, ss.topic_id, ss.activity_type_id, ss.source_type,
               ss.cycle_item_id, ss.schedule_block_id, ss.review_task_id,
               ss.mode, ss.status, ss.started_at_millis, ss.ended_at_millis,
               ss.duration_seconds, ss.pomodoro_count, ss.notes,
               ss.session_uid, ss.pending_post_summary,
               s.name AS subject_name, t.title AS topic_title, a.name AS activity_type_name
        FROM study_sessions ss
        LEFT JOIN subjects s ON s.id = ss.subject_id
        LEFT JOIN topics t ON t.id = ss.topic_id
        LEFT JOIN activity_types a ON a.id = ss.activity_type_id
        WHERE ss.pending_post_summary = 1
        ORDER BY ss.ended_at_millis DESC, ss.id DESC
        LIMIT 1
        """.trimIndent()

    private fun explainQueryPlan(sqlite: SupportSQLiteDatabase, sql: String): String =
        sqlite.query("EXPLAIN QUERY PLAN $sql").use { c ->
            val details = mutableListOf<String>()
            while (c.moveToNext()) details += c.getString(3)
            details.joinToString(" | ")
        }

    private suspend fun insertSession(
        subjectId: Long? = null,
        topicId: Long? = null,
        startedAt: Long,
        endedAt: Long,
        pending: Boolean,
        uid: String,
    ): Long = repo.recordSessionAndAdvanceIdempotent(
        StudySession(
            subjectId = subjectId,
            topicId = topicId,
            sourceType = SessionSourceType.FREE,
            mode = SessionMode.FOCUS,
            status = SessionStatus.COMPLETED,
            startedAtMillis = startedAt,
            endedAtMillis = endedAt,
            durationSeconds = ((endedAt - startedAt) / 1_000L).toInt().coerceAtLeast(60),
            pomodoroCount = 1,
            sessionUid = uid,
            pendingPostSummary = pending,
        ),
    ).sessionId

    @Test
    fun pendingSummary_handles_empty_single_multiple_ordering_and_id_tiebreak() = runTest {
        val subjectId = repo.saveSubject(Subject(name = "Direito Constitucional"))
        val topicId = repo.saveTopic(Topic(subjectId = subjectId, title = "Direitos Fundamentais"))

        // 1. No pending summary
        insertSession(subjectId, topicId, 1_000L, 61_000L, pending = false, uid = "p6-non-pending")
        assertNull(repo.observePendingPostSummarySession().first())

        // 2. Single pending summary
        val singleId = insertSession(subjectId, topicId, 10_000L, 100_000L, pending = true, uid = "p6-single")
        val single = repo.observePendingPostSummarySession().first()
        assertNotNull(single)
        assertEquals(singleId, single!!.id)
        assertEquals("Direito Constitucional", single.subjectName)
        assertEquals("Direitos Fundamentais", single.topicTitle)

        // 3 & 4. Multiple pending summaries: picks highest ended_at_millis
        val olderId = insertSession(subjectId, topicId, 5_000L, 90_000L, pending = true, uid = "p6-older")
        assertEquals(singleId, repo.observePendingPostSummarySession().first()!!.id)
        val newerId = insertSession(subjectId, topicId, 20_000L, 200_000L, pending = true, uid = "p6-newer")
        assertEquals(newerId, repo.observePendingPostSummarySession().first()!!.id)

        // 5. Tie on ended_at_millis: picks highest id (DESC)
        val tieNewerId = insertSession(subjectId, topicId, 25_000L, 200_000L, pending = true, uid = "p6-tie")
        assertTrue(tieNewerId > newerId)
        assertEquals(tieNewerId, repo.observePendingPostSummarySession().first()!!.id)

        // 7. Confirming the latest falls back cleanly to the next pending, then null
        repo.markPostSummaryCompleted(tieNewerId, "Resumo concluído")
        assertEquals(newerId, repo.observePendingPostSummarySession().first()!!.id)
        repo.dismissPostSummaryPermanently(newerId)
        assertEquals(singleId, repo.observePendingPostSummarySession().first()!!.id)
        repo.dismissPostSummaryPermanently(singleId)
        assertEquals(olderId, repo.observePendingPostSummarySession().first()!!.id)
        repo.dismissPostSummaryPermanently(olderId)
        assertNull(repo.observePendingPostSummarySession().first())
    }

    private fun awaitCondition(timeoutMs: Long = 5_000L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(20))
            if (condition()) return
            Thread.sleep(10)
        }
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertTrue("Condition timed out after ${timeoutMs}ms", condition())
    }

    @Test
    fun pendingSummary_updates_reactively_on_create_and_confirm() = runTest {
        val observed = java.util.Collections.synchronizedList(mutableListOf<Long?>())
        val job = launch(kotlinx.coroutines.Dispatchers.IO) {
            repo.observePendingPostSummarySession().take(3).collect {
                observed += it?.id
            }
        }
        awaitCondition { observed.size >= 1 }
        assertEquals(listOf<Long?>(null), observed.toList())

        val createdId = insertSession(startedAt = 1_000L, endedAt = 61_000L, pending = true, uid = "p6-react-1")
        awaitCondition { observed.size >= 2 }
        assertEquals(listOf<Long?>(null, createdId), observed.toList())

        repo.markPostSummaryCompleted(createdId, "Anotação")
        awaitCondition { observed.size >= 3 }
        assertEquals(listOf(null, createdId, null), observed.toList())
        job.join()
    }

    @Test
    fun explainQueryPlan_uses_partial_index_without_full_scan_or_temp_btree_and_no_composite_indices() {
        val sqlite = db.openHelper.readableDatabase
        val plan = explainQueryPlan(sqlite, pendingSummaryQuery())

        assertTrue("Expected idx_study_sessions_pending_summary in plan, got: $plan", plan.contains("idx_study_sessions_pending_summary"))
        assertFalse("Unexpected TEMP B-TREE sort in plan: $plan", plan.contains("TEMP B-TREE"))
        assertFalse("Unexpected full table scan on study_sessions: $plan", plan.contains(Regex("\\bSCAN ss\\b(?! USING INDEX)")))

        // Verify exact partial index definition and absence of rejected composite indices
        val sessionIndices = indexNamesOn(sqlite, "study_sessions")
        assertTrue(sessionIndices.contains("idx_study_sessions_pending_summary"))
        assertFalse(sessionIndices.any { it.contains("subject_id_started_at") })
        assertFalse(sessionIndices.any { it.contains("mode_status_started_at") })

        val indexSql = sqlite.query(
            "SELECT sql FROM sqlite_master WHERE type = 'index' AND name = 'idx_study_sessions_pending_summary'",
        ).use { c ->
            assertTrue(c.moveToFirst())
            c.getString(0)
        }
        assertTrue(indexSql.contains("ended_at_millis DESC"))
        assertTrue(indexSql.contains("id DESC"))
        assertTrue(indexSql.contains("WHERE pending_post_summary = 1"))

        val reviewIndices = indexNamesOn(sqlite, "review_tasks")
        assertTrue(reviewIndices.contains("idx_review_tasks_unique_pending"))
    }

    @Test
    fun migration_v5_to_v6_preserves_data_pending_flags_review_partial_index_and_creates_p6_index() = runTest {
        val dbFile = context.getDatabasePath("migration_v5_v6_test.db")
        dbFile.parentFile?.mkdirs()
        if (dbFile.exists()) dbFile.delete()

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(5) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        createSchemaFromJson(db, 5)
                        // Simulate real v5 DB where idx_review_tasks_unique_pending was created by v5 onOpen
                        db.execSQL(
                            """
                            CREATE UNIQUE INDEX IF NOT EXISTS idx_review_tasks_unique_pending
                            ON review_tasks(topic_id, due_date_epoch_day)
                            WHERE status = 'PENDING'
                            """.trimIndent(),
                        )
                        db.execSQL("INSERT INTO subjects (id, name, name_key, color_token, is_archived) VALUES (1, 'Penal', 'penal', '#1565C0', 0)")
                        db.execSQL("INSERT INTO topics (id, subject_id, title, status, notes, sort_order, is_archived, review_intervals_csv) VALUES (10, 1, 'Dolo', 'IN_PROGRESS', '', 0, 0, '1,7,28')")
                        db.execSQL("INSERT INTO review_tasks (id, topic_id, subject_id, due_date_epoch_day, stage_index, interval_days, status, rationale) VALUES (20, 10, 1, 20700, 0, 1, 'PENDING', 'D+1')")
                        db.execSQL("INSERT INTO study_sessions (id, subject_id, topic_id, source_type, mode, status, started_at_millis, ended_at_millis, duration_seconds, pomodoro_count, notes, session_uid, pending_post_summary) VALUES (30, 1, 10, 'FREE', 'FOCUS', 'COMPLETED', 1000, 61000, 60, 1, 'ok', 'u-v5-30', 0)")
                        db.execSQL("INSERT INTO study_sessions (id, subject_id, topic_id, source_type, mode, status, started_at_millis, ended_at_millis, duration_seconds, pomodoro_count, notes, session_uid, pending_post_summary) VALUES (31, 1, 10, 'FREE', 'FOCUS', 'COMPLETED', 2000, 120000, 118, 1, 'pend-old', 'u-v5-31', 1)")
                        db.execSQL("INSERT INTO study_sessions (id, subject_id, topic_id, source_type, mode, status, started_at_millis, ended_at_millis, duration_seconds, pomodoro_count, notes, session_uid, pending_post_summary) VALUES (32, 1, 10, 'FREE', 'FOCUS', 'COMPLETED', 3000, 120000, 117, 1, 'pend-tie', 'u-v5-32', 1)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build(),
        )
        helper.writableDatabase.close()
        helper.close()

        val migrated = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.name)
            .addMigrations(AppDatabase.MIGRATION_5_6)
            .addCallback(object : RoomDatabase.Callback() {
                override fun onOpen(db: SupportSQLiteDatabase) {
                    super.onOpen(db)
                    AppDatabase.createPartialIndices(db)
                }
            })
            .allowMainThreadQueries()
            .build()
        try {
            val sqlite = migrated.openHelper.writableDatabase
            sqlite.query("PRAGMA user_version").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(6, c.getInt(0))
            }
            sqlite.query("PRAGMA foreign_key_check").use { c ->
                assertFalse("Expected clean foreign_key_check", c.moveToFirst())
            }

            // Both partial indices exist after migration
            assertTrue(indexNamesOn(sqlite, "study_sessions").contains("idx_study_sessions_pending_summary"))
            assertTrue(indexNamesOn(sqlite, "review_tasks").contains("idx_review_tasks_unique_pending"))

            // Partial unique index on review_tasks still enforces uniqueness
            val dupErr = runCatching {
                sqlite.execSQL("INSERT INTO review_tasks (topic_id, subject_id, due_date_epoch_day, stage_index, interval_days, status, rationale) VALUES (10, 1, 20700, 1, 7, 'PENDING', 'dup')")
            }.exceptionOrNull()
            assertTrue(dupErr is SQLiteConstraintException)

            // All 3 sessions, fields, JOINs & pending flags preserved; tie-break returns id=32
            val allSessions = migrated.sessionDao().observeSessionsAll().first()
            assertEquals(3, allSessions.size)
            val byId = allSessions.associateBy { it.id }
            assertFalse(byId[30L]!!.pendingPostSummary)
            assertEquals("ok", byId[30L]!!.notes)
            assertEquals("u-v5-30", byId[30L]!!.sessionUid)
            assertTrue(byId[31L]!!.pendingPostSummary)
            assertEquals("pend-old", byId[31L]!!.notes)
            assertEquals(118, byId[31L]!!.durationSeconds)
            assertTrue(byId[32L]!!.pendingPostSummary)
            assertEquals("pend-tie", byId[32L]!!.notes)
            assertEquals(120_000L, byId[32L]!!.endedAtMillis)

            val migratedRepo = StudyRepositoryImpl(migrated)
            val topPending = migratedRepo.observePendingPostSummarySession().first()!!
            assertEquals(32L, topPending.id)
            assertEquals("Penal", topPending.subjectName)
            assertEquals("Dolo", topPending.topicTitle)

            // Plan uses the new partial index without temp B-tree
            val plan = explainQueryPlan(sqlite, pendingSummaryQuery())
            assertTrue("Expected idx_study_sessions_pending_summary, got: $plan", plan.contains("idx_study_sessions_pending_summary"))
            assertFalse("Unexpected TEMP B-TREE: $plan", plan.contains("TEMP B-TREE"))

            // Confirming clears pending_post_summary and advances to id=31
            migratedRepo.markPostSummaryCompleted(32L, "Confirmado pós-migração")
            assertEquals(31L, migratedRepo.observePendingPostSummarySession().first()!!.id)

            // Backup JSON version must remain 5 and restore must keep both partial indices intact
            assertEquals(5, LocalBackupManager.CURRENT_SCHEMA_VERSION)
            val backupManager = LocalBackupManager(migrated, SettingsDataStore(context), context.cacheDir)
            val backupFile = File(context.cacheDir, "p6_roundtrip_backup.json")
            try {
                backupFile.outputStream().use { backupManager.exportToStream(it) }
                assertEquals(5, JSONObject(backupFile.readText(Charsets.UTF_8)).getInt("schemaVersion"))
                backupManager.importFromStream { backupFile.inputStream() }
            } finally {
                backupFile.delete()
            }
            assertTrue(indexNamesOn(sqlite, "study_sessions").contains("idx_study_sessions_pending_summary"))
            assertTrue(indexNamesOn(sqlite, "review_tasks").contains("idx_review_tasks_unique_pending"))
            assertEquals(31L, migratedRepo.observePendingPostSummarySession().first()!!.id)
        } finally {
            migrated.close()
            dbFile.delete()
        }
    }
}
