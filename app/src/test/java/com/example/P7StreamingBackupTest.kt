package com.example

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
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
import com.example.domain.ThemeMode
import com.example.domain.Topic
import com.example.domain.TopicStatus
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import androidx.room.Room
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
class P7StreamingBackupTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var settingsStore: SettingsDataStore
    private lateinit var repo: StudyRepositoryImpl
    private lateinit var backupManager: LocalBackupManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = AppDatabase.build(context, inMemory = true)
        settingsStore = SettingsDataStore(context)
        repo = StudyRepositoryImpl(db)
        backupManager = LocalBackupManager(db, settingsStore, context.cacheDir)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun indexNamesOn(table: String): Set<String> = buildSet {
        db.openHelper.readableDatabase.query("PRAGMA index_list('$table')").use { c ->
            val col = c.getColumnIndexOrThrow("name")
            while (c.moveToNext()) add(c.getString(col))
        }
    }

    private fun pendingSummaryPlan(): String =
        db.openHelper.readableDatabase.query(
            """
            EXPLAIN QUERY PLAN
            SELECT ss.id FROM study_sessions ss
            LEFT JOIN subjects s ON s.id = ss.subject_id
            LEFT JOIN topics t ON t.id = ss.topic_id
            LEFT JOIN activity_types a ON a.id = ss.activity_type_id
            WHERE ss.pending_post_summary = 1
            ORDER BY ss.ended_at_millis DESC, ss.id DESC
            LIMIT 1
            """.trimIndent(),
        ).use { c ->
            buildList { while (c.moveToNext()) add(c.getString(3)) }.joinToString(" | ")
        }

    @Test
    fun roundTrip_streaming_preserves_data_nulls_unicode_settings_compact_json_and_partial_indices() = runTest {
        settingsStore.updateThemeMode(ThemeMode.DARK)
        settingsStore.updateAutoEnableBlocker(true)
        val subjId = repo.saveSubject(Subject(name = "Direito \"Administrativo\"", colorToken = "#1E88E5"))
        val topicId = repo.saveTopic(
            Topic(
                subjectId = subjId,
                title = "Atos\nAdministrativos",
                status = TopicStatus.IN_PROGRESS,
                reviewIntervalsCsv = "1,7,28",
            ),
        )
        val sessId = repo.recordSessionAndAdvanceIdempotent(
            StudySession(
                subjectId = subjId,
                topicId = topicId,
                sourceType = SessionSourceType.FREE,
                mode = SessionMode.FOCUS,
                status = SessionStatus.COMPLETED,
                startedAtMillis = 1_700_000_000_000L,
                endedAtMillis = 1_700_000_001_500L,
                durationSeconds = 1500,
                pomodoroCount = 1,
                notes = "Linha 1\n\"Aspas\" — acentuação çãé & \\barra",
                sessionUid = "p7-uid-rt-1",
                pendingPostSummary = true,
            ),
        ).sessionId
        // Session with NULL subject/topic/activity refs
        repo.recordSessionAndAdvanceIdempotent(
            StudySession(
                subjectId = null,
                topicId = null,
                sourceType = SessionSourceType.FREE,
                mode = SessionMode.FOCUS,
                status = SessionStatus.COMPLETED,
                startedAtMillis = 1_700_000_002_000L,
                endedAtMillis = 1_700_000_003_500L,
                durationSeconds = 1500,
                pomodoroCount = 1,
                notes = "",
                sessionUid = "p7-uid-rt-2",
                pendingPostSummary = false,
            ),
        )
        db.openHelper.writableDatabase.execSQL(
            "INSERT INTO review_tasks (id, topic_id, subject_id, due_date_epoch_day, stage_index, interval_days, status, rationale) VALUES (50, ?, ?, 20800, 0, 1, 'PENDING', 'D+1')",
            arrayOf<Any>(topicId, subjId),
        )

        val file = File(context.cacheDir, "p7_roundtrip_test.json")
        try {
            file.outputStream().use { backupManager.exportToStream(it) }
            val text = file.readText(Charsets.UTF_8)
            assertEquals(5, LocalBackupManager.CURRENT_SCHEMA_VERSION)
            assertFalse("Expected compact JSON without indentation", text.contains("\n  \"schemaVersion\""))
            val root = JSONObject(text)
            assertEquals(5, root.getInt("schemaVersion"))
            assertFalse(root.getJSONObject("settings").has("defaultReviewIntervalsCsv"))

            // Wipe DB + change setting before restore
            db.openHelper.writableDatabase.execSQL("DELETE FROM study_sessions")
            db.openHelper.writableDatabase.execSQL("DELETE FROM review_tasks")
            db.openHelper.writableDatabase.execSQL("DELETE FROM topics")
            db.openHelper.writableDatabase.execSQL("DELETE FROM subjects")
            settingsStore.updateThemeMode(ThemeMode.LIGHT)

            val summary = backupManager.importFromStream { file.inputStream() }
            assertEquals(5, summary.schemaVersion)
            assertEquals(1, summary.subjectsCount)
            assertEquals(1, summary.topicsCount)
            assertEquals(2, summary.sessionsCount)
            assertEquals(1, summary.reviewsCount)

            val restoredSubject = repo.observeSubjects(includeArchived = true).first().single()
            assertEquals("Direito \"Administrativo\"", restoredSubject.name)
            assertEquals("#1E88E5", restoredSubject.colorToken)
            val restoredTopic = repo.observeAllTopics().first().single()
            assertEquals("Atos\nAdministrativos", restoredTopic.title)
            assertEquals("1,7,28", restoredTopic.reviewIntervalsCsv)
            val sessions = db.sessionDao().observeSessionsAll().first().associateBy { it.sessionUid }
            assertEquals("Linha 1\n\"Aspas\" — acentuação çãé & \\barra", sessions["p7-uid-rt-1"]!!.notes)
            assertTrue(sessions["p7-uid-rt-1"]!!.pendingPostSummary)
            assertNull(sessions["p7-uid-rt-2"]!!.subjectId)
            assertEquals(sessId, repo.observePendingPostSummarySession().first()!!.id)
            assertEquals(ThemeMode.DARK, settingsStore.getSettingsSync().themeMode)
            assertTrue(settingsStore.getSettingsSync().autoEnableBlockerOnFocus)

            // Both partial indices present, enforced, and used by query planner
            assertTrue(indexNamesOn("review_tasks").contains("idx_review_tasks_unique_pending"))
            assertTrue(indexNamesOn("study_sessions").contains("idx_study_sessions_pending_summary"))
            val dupErr = runCatching {
                db.openHelper.writableDatabase.execSQL(
                    "INSERT INTO review_tasks (topic_id, subject_id, due_date_epoch_day, stage_index, interval_days, status, rationale) VALUES (?, ?, 20800, 1, 7, 'PENDING', 'dup')",
                    arrayOf<Any>(topicId, subjId),
                )
            }.exceptionOrNull()
            assertTrue(dupErr is SQLiteConstraintException)
            val plan = pendingSummaryPlan()
            assertTrue("Expected partial index in plan, got: $plan", plan.contains("idx_study_sessions_pending_summary"))
            assertFalse("Unexpected TEMP B-TREE in plan: $plan", plan.contains("TEMP B-TREE"))
        } finally {
            file.delete()
        }
    }

    @Test
    fun import_handles_reordered_root_keys_and_child_before_parent_tables() = runTest {
        // tables appears FIRST (with study_sessions before subjects/topics), settings SECOND, schemaVersion LAST
        val json = """
            {
              "tables": {
                "study_sessions": [
                  {"id": 99, "subject_id": 1, "topic_id": 10, "activity_type_id": null, "source_type": "FREE", "mode": "FOCUS", "status": "COMPLETED", "started_at_millis": 1000, "ended_at_millis": 61000, "duration_seconds": 60, "pomodoro_count": 1, "notes": "ordem invertida", "session_uid": "p7-inv-1", "pending_post_summary": 1}
                ],
                "topics": [
                  {"id": 10, "subject_id": 1, "title": "Controle", "status": "NOT_STARTED", "notes": "", "sort_order": 0, "is_archived": 0}
                ],
                "subjects": [
                  {"id": 1, "name": "Constitucional", "name_key": "constitucional", "color_token": "primary", "is_archived": 0}
                ]
              },
              "settings": {
                "focusMinutes": 40,
                "defaultReviewIntervalsCsv": "3,14,999",
                "themeMode": "DARK"
              },
              "exportedAtMillis": 123456789,
              "schemaVersion": 4
            }
        """.trimIndent()

        val summary = backupManager.importFromStream { json.byteInputStream(Charsets.UTF_8) }
        assertEquals(4, summary.schemaVersion)
        assertEquals(123456789L, summary.exportedAtMillis)
        assertEquals(1, summary.subjectsCount)
        assertEquals(1, summary.topicsCount)
        assertEquals(1, summary.sessionsCount)
        assertEquals("3,14", repo.observeAllTopics().first().single().reviewIntervalsCsv)
        assertEquals(40, settingsStore.getSettingsSync().pomodoro.focusMinutes)
        assertEquals(ThemeMode.DARK, settingsStore.getSettingsSync().themeMode)
        assertEquals(99L, repo.observePendingPostSummarySession().first()!!.id)
    }

    @Test
    fun import_supports_legacy_versions_v1_through_v5() = runTest {
        for (version in 1..5) {
            val intervalsClause = if (version >= 5) ""","review_intervals_csv":"5,20"""" else ""
            val legacyCsv = if (version < 5) ""","defaultReviewIntervalsCsv":"1,5,15"""" else ""
            val json = """
                {
                  "schemaVersion": $version,
                  "settings": {"focusMinutes": ${20 + version}$legacyCsv},
                  "tables": {
                    "exams": [{"id": 1, "name": "Legacy"}],
                    "subjects": [{"id": 1, "name": "Mat v$version", "name_key": "mat v$version", "color_token": "primary", "is_archived": 0, "default_weight": 3}],
                    "topics": [{"id": 1, "subject_id": 1, "title": "Tópico v$version", "status": "NOT_STARTED", "notes": "", "sort_order": 0, "is_archived": 0$intervalsClause}]
                  }
                }
            """.trimIndent()

            val summary = backupManager.importFromStream { json.byteInputStream(Charsets.UTF_8) }
            assertEquals(version, summary.schemaVersion)
            assertEquals(20 + version, settingsStore.getSettingsSync().pomodoro.focusMinutes)
            val expectedCsv = if (version >= 5) "5,20" else "1,5"
            assertEquals("v$version csv mismatch", expectedCsv, repo.observeAllTopics().first().single().reviewIntervalsCsv)
        }
    }

    @Test
    fun import_rolls_back_completely_on_corrupt_truncated_trailing_garbage_or_invalid_fk() = runTest {
        settingsStore.updateThemeMode(ThemeMode.DARK)
        val subjId = repo.saveSubject(Subject(name = "Original", colorToken = "primary"))
        repo.saveTopic(Topic(subjectId = subjId, title = "Preservado", reviewIntervalsCsv = "1,7"))

        val validStartTruncatedMid = """
            {"schemaVersion":5,"tables":{"subjects":[{"id":2,"name":"Novo","name_key":"novo","color_token":"primary","is_archived":0}],"topics":[{"id":2,"subject_id":2,"title":"Trun
        """.trimIndent()
        val trailingGarbage = """
            {"schemaVersion":5,"tables":{"subjects":[{"id":2,"name":"Novo","name_key":"novo","color_token":"primary","is_archived":0}]}} garbage
        """.trimIndent()
        val brokenFk = """
            {"schemaVersion":5,"tables":{"topics":[{"id":2,"subject_id":9999,"title":"Orfao","status":"NOT_STARTED","notes":"","sort_order":0,"is_archived":0,"review_intervals_csv":"1"}]}}
        """.trimIndent()
        val dupPendingReview = """
            {
              "schemaVersion":5,
              "tables":{
                "subjects":[{"id":2,"name":"Novo","name_key":"novo","color_token":"primary","is_archived":0}],
                "topics":[{"id":2,"subject_id":2,"title":"T","status":"NOT_STARTED","notes":"","sort_order":0,"is_archived":0,"review_intervals_csv":"1"}],
                "review_tasks":[
                  {"id":1,"topic_id":2,"subject_id":2,"due_date_epoch_day":20800,"stage_index":0,"interval_days":1,"status":"PENDING","rationale":"a"},
                  {"id":2,"topic_id":2,"subject_id":2,"due_date_epoch_day":20800,"stage_index":1,"interval_days":7,"status":"PENDING","rationale":"b"}
                ]
              }
            }
        """.trimIndent()
        val invalidPayloads = listOf(
            "",
            "{not-valid",
            """{"schemaVersion":99,"tables":{}}""",
            """{"schemaVersion":5}""",
            """{"schemaVersion":5,"settings":"oops","tables":{}}""",
            validStartTruncatedMid,
            trailingGarbage,
            brokenFk,
            dupPendingReview,
        )

        for (payload in invalidPayloads) {
            val err = runCatching { backupManager.importFromStream { payload.byteInputStream(Charsets.UTF_8) } }.exceptionOrNull()
            assertNotNull("Expected failure for payload: ${payload.take(60)}", err)
            assertEquals("Original", repo.observeSubjects(includeArchived = true).first().single().name)
            assertEquals("Preservado", repo.observeAllTopics().first().single().title)
            assertEquals(ThemeMode.DARK, settingsStore.getSettingsSync().themeMode)
        }
        assertTrue(indexNamesOn("review_tasks").contains("idx_review_tasks_unique_pending"))
        assertTrue(indexNamesOn("study_sessions").contains("idx_study_sessions_pending_summary"))
    }

    private fun openFileDb(name: String): Pair<AppDatabase, File> {
        val dbFile = context.getDatabasePath(name)
        dbFile.parentFile?.mkdirs()
        listOf("", "-wal", "-shm").forEach { File(dbFile.path + it).delete() }
        val fileDb = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
            .addMigrations(
                AppDatabase.MIGRATION_1_2,
                AppDatabase.MIGRATION_2_3,
                AppDatabase.MIGRATION_3_4,
                AppDatabase.MIGRATION_4_5,
                AppDatabase.MIGRATION_5_6,
            )
            .addCallback(object : androidx.room.RoomDatabase.Callback() {
                override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                    super.onCreate(db)
                    AppDatabase.createPartialIndices(db)
                }

                override fun onOpen(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                    super.onOpen(db)
                    AppDatabase.createPartialIndices(db)
                }
            })
            .build()
        return fileDb to dbFile
    }

    private fun cleanupDbFiles(dbFile: File) {
        listOf("", "-wal", "-shm").forEach { File(dbFile.path + it).delete() }
    }

    private fun readJournalMode(targetDb: AppDatabase): String =
        targetDb.openHelper.readableDatabase.query("PRAGMA journal_mode").use { c ->
            if (c.moveToFirst()) c.getString(0) else "unknown"
        }

    @Test
    fun export_snapshot_excludes_concurrent_subject_and_topic_writes_on_file_db() = runBlocking {
        val (fileDb, dbFile) = openFileDb("p7_snapshot_concurrency.db")
        val (restoreDb, restoreDbFile) = openFileDb("p7_snapshot_restore.db")
        val tempDir = File(context.cacheDir, "p7_snap_tmp_${System.nanoTime()}").apply { mkdirs() }
        val backupFile = File(tempDir, "concurrent_export.json")
        try {
            val fileRepo = StudyRepositoryImpl(fileDb)
            val fileBackup = LocalBackupManager(fileDb, settingsStore, tempDir)
            val initSubjId = fileRepo.saveSubject(Subject(name = "Inicial", colorToken = "primary"))
            fileRepo.saveTopic(Topic(subjectId = initSubjId, title = "Tópico Inicial", reviewIntervalsCsv = "1,7"))

            val journalMode = readJournalMode(fileDb)
            val walFile = File(dbFile.path + "-wal")
            val walBytesBefore = if (walFile.exists()) walFile.length() else 0L

            val snapshotEstablished = CountDownLatch(1)
            val writerCommitted = CountDownLatch(1)
            fileBackup.onAfterFirstTableExportedForTest = {
                snapshotEstablished.countDown()
                check(writerCommitted.await(10, TimeUnit.SECONDS)) { "Concurrent writer did not commit before export timeout" }
            }

            val exportJob = async(Dispatchers.IO) {
                backupFile.outputStream().use { fileBackup.exportToStream(it) }
            }

            assertTrue("Snapshot was not established in time", snapshotEstablished.await(10, TimeUnit.SECONDS))

            // Concurrent write commits on a separate thread/connection WHILE reader snapshot is held open.
            val writeStartNs = System.nanoTime()
            val newSubjId = fileRepo.saveSubject(Subject(name = "Concorrente", colorToken = "#E53935"))
            fileRepo.saveTopic(Topic(subjectId = newSubjId, title = "Assunto Concorrente", reviewIntervalsCsv = "3,14"))
            val writerMs = (System.nanoTime() - writeStartNs) / 1_000_000.0
            val walBytesDuringSnapshot = if (walFile.exists()) walFile.length() else 0L
            writerCommitted.countDown()

            exportJob.await()

            // Verify checkpoint succeeds after snapshot reader closes.
            val checkpointResult = fileDb.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { c ->
                if (c.moveToFirst()) "${c.getInt(0)},${c.getInt(1)},${c.getInt(2)}" else "none"
            }
            val walBytesAfterCheckpoint = if (walFile.exists()) walFile.length() else 0L
            println("P7_SNAPSHOT journalMode=$journalMode writerMs=%.2f walBefore=$walBytesBefore walDuring=$walBytesDuringSnapshot walAfterCkpt=$walBytesAfterCheckpoint ckpt=$checkpointResult".format(writerMs))

            // Restore into clean DB and prove neither concurrent subject nor topic appears.
            val restoreBackup = LocalBackupManager(restoreDb, settingsStore, tempDir)
            val restoreRepo = StudyRepositoryImpl(restoreDb)
            val summary = restoreBackup.importFromStream { backupFile.inputStream() }
            assertEquals(1, summary.subjectsCount)
            assertEquals(1, summary.topicsCount)
            assertEquals(listOf("Inicial"), restoreRepo.observeSubjects(includeArchived = true).first().map { it.name })
            assertEquals(listOf("Tópico Inicial"), restoreRepo.observeAllTopics().first().map { it.title })

            // Original DB MUST contain both initial and concurrent rows.
            assertEquals(
                setOf("Inicial", "Concorrente"),
                fileRepo.observeSubjects(includeArchived = true).first().map { it.name }.toSet(),
            )
            assertEquals(
                setOf("Tópico Inicial", "Assunto Concorrente"),
                fileRepo.observeAllTopics().first().map { it.title }.toSet(),
            )
        } finally {
            fileDb.close()
            restoreDb.close()
            cleanupDbFiles(dbFile)
            cleanupDbFiles(restoreDbFile)
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun export_snapshot_excludes_concurrent_insert_between_keyset_pages() = runBlocking {
        val (fileDb, dbFile) = openFileDb("p7_multipage_snapshot.db")
        val (restoreDb, restoreDbFile) = openFileDb("p7_multipage_restore.db")
        val tempDir = File(context.cacheDir, "p7_mp_tmp_${System.nanoTime()}").apply { mkdirs() }
        val backupFile = File(tempDir, "multipage_export.json")
        try {
            // Seed 550 sessions (> EXPORT_BATCH_SIZE = 500) so export executes 2 keyset pages on study_sessions.
            val sqlDb = fileDb.openHelper.writableDatabase
            sqlDb.beginTransaction()
            try {
                val stmt = sqlDb.compileStatement(
                    "INSERT INTO study_sessions (id, source_type, mode, status, started_at_millis, ended_at_millis, duration_seconds, pomodoro_count, notes, session_uid, pending_post_summary) VALUES (?, 'FREE', 'FOCUS', 'COMPLETED', ?, ?, 1500, 1, 'seed', ?, 0)",
                )
                for (i in 1L..550L) {
                    stmt.clearBindings()
                    stmt.bindLong(1, i)
                    stmt.bindLong(2, 1_700_000_000_000L + i)
                    stmt.bindLong(3, 1_700_000_001_500L + i)
                    stmt.bindString(4, "mp-uid-$i")
                    stmt.executeInsert()
                }
                stmt.close()
                sqlDb.setTransactionSuccessful()
            } finally {
                sqlDb.endTransaction()
            }

            val firstBatchRead = CountDownLatch(1)
            val writerCommitted = CountDownLatch(1)
            val fileBackup = LocalBackupManager(fileDb, settingsStore, tempDir)
            fileBackup.onAfterBatchExportedForTest = { table, batchIndex ->
                if (table == "study_sessions" && batchIndex == 0) {
                    firstBatchRead.countDown()
                    check(writerCommitted.await(10, TimeUnit.SECONDS)) { "Writer did not commit between pages" }
                }
            }

            val exportJob = async(Dispatchers.IO) {
                backupFile.outputStream().use { fileBackup.exportToStream(it) }
            }
            assertTrue("First page was not read in time", firstBatchRead.await(10, TimeUnit.SECONDS))

            // Insert row id=999 (which would land on page 2 if snapshot were broken).
            fileDb.openHelper.writableDatabase.execSQL(
                "INSERT INTO study_sessions (id, source_type, mode, status, started_at_millis, ended_at_millis, duration_seconds, pomodoro_count, notes, session_uid, pending_post_summary) VALUES (999, 'FREE', 'FOCUS', 'COMPLETED', 1700000999000, 1700000999500, 1500, 1, 'after-page-1', 'mp-uid-999', 0)",
            )
            writerCommitted.countDown()
            exportJob.await()

            val restoreBackup = LocalBackupManager(restoreDb, settingsStore, tempDir)
            val summary = restoreBackup.importFromStream { backupFile.inputStream() }
            assertEquals("Page 2 must see snapshot before id=999", 550, summary.sessionsCount)

            val originalCount = fileDb.openHelper.readableDatabase.query("SELECT COUNT(*) FROM study_sessions").use { c ->
                c.moveToFirst(); c.getInt(0)
            }
            assertEquals(551, originalCount)
        } finally {
            fileDb.close()
            restoreDb.close()
            cleanupDbFiles(dbFile)
            cleanupDbFiles(restoreDbFile)
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun export_cleans_temp_file_on_output_failure_and_cancellation() = runBlocking {
        val tempDir = File(context.cacheDir, "p7_cleanup_${System.nanoTime()}").apply { mkdirs() }
        try {
            repo.saveSubject(Subject(name = "Cleanup", colorToken = "primary"))
            val bm = LocalBackupManager(db, settingsStore, tempDir)

            var tempSeenBeforeCopy: File? = null
            bm.onBeforeCopyToOutputForTest = { f ->
                tempSeenBeforeCopy = f
                assertTrue("Temp file must exist before copy", f.exists() && f.length() > 0L)
            }

            val failingStream = object : OutputStream() {
                override fun write(b: Int) = throw IOException("Simulated SAF write failure")
                override fun write(b: ByteArray, off: Int, len: Int) = throw IOException("Simulated SAF write failure")
            }
            val ioErr = runCatching { bm.exportToStream(failingStream) }.exceptionOrNull()
            assertTrue(ioErr is IOException)
            assertNotNull(tempSeenBeforeCopy)
            assertFalse("Temp file must be deleted on write failure", tempSeenBeforeCopy!!.exists())
            assertTrue("No orphan temp files expected", tempDir.listFiles().orEmpty().isEmpty())

            // Cancellation before copy must also delete temp file
            val cancelReady = CountDownLatch(1)
            val releaseCancel = CountDownLatch(1)
            bm.onAfterFirstTableExportedForTest = {
                cancelReady.countDown()
                releaseCancel.await(5, TimeUnit.SECONDS)
            }
            bm.onBeforeCopyToOutputForTest = null
            var cancelled = false
            val job = launch(Dispatchers.IO) {
                try {
                    bm.exportToStream(failingStream)
                } catch (_: CancellationException) {
                    cancelled = true
                }
            }
            assertTrue(cancelReady.await(5, TimeUnit.SECONDS))
            job.cancel()
            releaseCancel.countDown()
            job.join()
            assertTrue(cancelled)
            assertTrue("No orphan temp files expected after cancellation", tempDir.listFiles().orEmpty().isEmpty())
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
