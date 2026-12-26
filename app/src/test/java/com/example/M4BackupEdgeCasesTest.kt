package com.example

import android.content.Context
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
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class M4BackupEdgeCasesTest {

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

    @Test
    fun m4_1_settings_coercion_invalid_types_unknown_fields_and_null_vs_empty_object() = runTest {
        // Out-of-range numbers, stringified values, invalid enum/types, and unknown keys
        val weirdSettingsJson = """
            {
              "schemaVersion": 5,
              "exportedAtMillis": "1700000000123",
              "unknownRootField": [1, 2, 3],
              "settings": {
                "focusMinutes": 999,
                "shortBreakMinutes": 0,
                "longBreakMinutes": 500,
                "cyclesBeforeLongBreak": -5,
                "dailyGoalPomodoros": 99,
                "interruptedMinSeconds": 2,
                "soundEnabled": "true",
                "vibrationEnabled": "yes",
                "autoStartBreak": 123,
                "keepScreenOn": null,
                "keepBlockerOnBreak": "false",
                "themeMode": "INVALID_THEME",
                "autoEnableBlockerOnFocus": true,
                "redirectModeEnabled": "not-bool",
                "futureSetting": {"nested": true}
              },
              "tables": {}
            }
        """.trimIndent()

        val summary = backupManager.importFromStream { weirdSettingsJson.byteInputStream(Charsets.UTF_8) }
        assertEquals(1700000000123L, summary.exportedAtMillis)

        val restored = settingsStore.getSettingsSync()
        assertEquals(240, restored.pomodoro.focusMinutes)
        assertEquals(1, restored.pomodoro.shortBreakMinutes)
        assertEquals(120, restored.pomodoro.longBreakMinutes)
        assertEquals(1, restored.pomodoro.cyclesBeforeLongBreak)
        assertEquals(50, restored.pomodoro.dailyGoalPomodoros)
        assertEquals(10, restored.pomodoro.interruptedMinSeconds)
        assertTrue(restored.pomodoro.soundEnabled)
        assertTrue(restored.pomodoro.vibrationEnabled) // invalid string -> default true
        assertFalse(restored.pomodoro.autoStartBreak) // wrong token type -> default false
        assertFalse(restored.pomodoro.keepScreenOn) // null -> default false
        assertFalse(restored.pomodoro.keepBlockerOnBreak)
        assertEquals(ThemeMode.SYSTEM, restored.themeMode) // invalid enum -> SYSTEM
        assertTrue(restored.autoEnableBlockerOnFocus)
        assertFalse(restored.redirectModeEnabled) // invalid string -> default false

        // String-encoded numeric fields and empty/missing fields
        val stringNumsJson = """
            {
              "schemaVersion": "5",
              "settings": {
                "focusMinutes": "35",
                "shortBreakMinutes": "abc",
                "longBreakMinutes": []
              },
              "tables": {}
            }
        """.trimIndent()
        backupManager.importFromStream { stringNumsJson.byteInputStream(Charsets.UTF_8) }
        val fromStrings = settingsStore.getSettingsSync()
        assertEquals(35, fromStrings.pomodoro.focusMinutes)
        assertEquals(5, fromStrings.pomodoro.shortBreakMinutes) // invalid string -> default 5
        assertEquals(15, fromStrings.pomodoro.longBreakMinutes) // array skipped -> default 15

        // settings: null preserves previously persisted DataStore values
        settingsStore.updateThemeMode(ThemeMode.DARK)
        val nullSettingsJson = """{"schemaVersion":5,"settings":null,"tables":{}}"""
        backupManager.importFromStream { nullSettingsJson.byteInputStream(Charsets.UTF_8) }
        assertEquals(ThemeMode.DARK, settingsStore.getSettingsSync().themeMode)

        // settings: {} resets settings to defaults
        val emptySettingsJson = """{"schemaVersion":5,"settings":{},"tables":{}}"""
        backupManager.importFromStream { emptySettingsJson.byteInputStream(Charsets.UTF_8) }
        val defaults = settingsStore.getSettingsSync()
        assertEquals(25, defaults.pomodoro.focusMinutes)
        assertEquals(ThemeMode.SYSTEM, defaults.themeMode)
    }

    @Test
    fun m4_1_rejects_invalid_schema_versions_malformed_tables_and_column_types_with_rollback() = runTest {
        settingsStore.updateThemeMode(ThemeMode.DARK)
        val subjId = repo.saveSubject(Subject(name = "Original", colorToken = "primary"))
        repo.saveTopic(Topic(subjectId = subjId, title = "Preservado", reviewIntervalsCsv = "1,7"))

        val invalidPayloads = listOf(
            """{"schemaVersion":0,"tables":{}}""",
            """{"schemaVersion":6,"tables":{}}""",
            """{"schemaVersion":5,"tables":[]}""",
            """{"schemaVersion":5,"tables":null}""",
            """{"schemaVersion":5,"tables":{"subjects":{}}}""",
            """{"schemaVersion":5,"tables":{"subjects":[123]}}""",
            """{"schemaVersion":5,"tables":{"subjects":[{"id":2,"name":["bad"],"name_key":"x","color_token":"primary","is_archived":0}]}}""",
        )

        for (payload in invalidPayloads) {
            val err = runCatching {
                backupManager.importFromStream { payload.byteInputStream(Charsets.UTF_8) }
            }.exceptionOrNull()
            assertNotNull("Expected failure for payload: $payload", err)
            assertEquals("Original", repo.observeSubjects(includeArchived = true).first().single().name)
            assertEquals("Preservado", repo.observeAllTopics().first().single().title)
            assertEquals(ThemeMode.DARK, settingsStore.getSettingsSync().themeMode)
        }
    }

    @Test
    fun m4_2_two_pass_openInput_opens_twice_closes_both_and_preserves_db_on_second_open_or_read_failure() = runTest {
        settingsStore.updateThemeMode(ThemeMode.DARK)
        val subjId = repo.saveSubject(Subject(name = "Original", colorToken = "primary"))
        repo.saveTopic(Topic(subjectId = subjId, title = "Preservado", reviewIntervalsCsv = "1,7"))

        val validPayload = """
            {
              "schemaVersion": 5,
              "settings": {"themeMode": "LIGHT", "focusMinutes": 42},
              "tables": {
                "subjects": [{"id": 10, "name": "Novo", "name_key": "novo", "color_token": "primary", "is_archived": 0}],
                "topics": [{"id": 20, "subject_id": 10, "title": "Assunto Novo", "status": "NOT_STARTED", "notes": "", "sort_order": 0, "is_archived": 0, "review_intervals_csv": "3,7"}]
              }
            }
        """.trimIndent().toByteArray(Charsets.UTF_8)

        fun trackedStream(bytes: ByteArray, closeCounter: AtomicInteger): InputStream =
            object : FilterInputStream(ByteArrayInputStream(bytes)) {
                private var closed = false
                override fun close() {
                    if (!closed) {
                        closed = true
                        closeCounter.incrementAndGet()
                    }
                    super.close()
                }
            }

        // Failure on 2nd openInput() (non-reopenable SAF provider)
        val openCountFailOpen = AtomicInteger(0)
        val closeCountFailOpen = AtomicInteger(0)
        val secondOpenErr = runCatching {
            backupManager.importFromStream {
                if (openCountFailOpen.incrementAndGet() == 2) {
                    throw IOException("SAF stream cannot be reopened")
                }
                trackedStream(validPayload, closeCountFailOpen)
            }
        }.exceptionOrNull()
        assertTrue(secondOpenErr is IOException)
        assertEquals(2, openCountFailOpen.get())
        assertEquals(1, closeCountFailOpen.get())
        assertEquals("Original", repo.observeSubjects(includeArchived = true).first().single().name)
        assertEquals("Preservado", repo.observeAllTopics().first().single().title)
        assertEquals(ThemeMode.DARK, settingsStore.getSettingsSync().themeMode)

        // Failure mid-read on 2nd stream (after tables cleared inside transaction) rolls back completely
        val openCountFailMid = AtomicInteger(0)
        val closeCountFailMid = AtomicInteger(0)
        val midReadErr = runCatching {
            backupManager.importFromStream {
                if (openCountFailMid.incrementAndGet() == 1) {
                    trackedStream(validPayload, closeCountFailMid)
                } else {
                    object : FilterInputStream(ByteArrayInputStream(validPayload)) {
                        private var reads = 0
                        private var closed = false
                        override fun read(b: ByteArray, off: Int, len: Int): Int {
                            if (reads++ > 0) throw IOException("Truncated on second pass")
                            return super.read(b, off, minOf(len, 64))
                        }

                        override fun close() {
                            if (!closed) {
                                closed = true
                                closeCountFailMid.incrementAndGet()
                            }
                            super.close()
                        }
                    }
                }
            }
        }.exceptionOrNull()
        assertNotNull(midReadErr)
        assertEquals(2, openCountFailMid.get())
        assertEquals(2, closeCountFailMid.get())
        assertEquals("Original", repo.observeSubjects(includeArchived = true).first().single().name)
        assertEquals("Preservado", repo.observeAllTopics().first().single().title)
        assertEquals(ThemeMode.DARK, settingsStore.getSettingsSync().themeMode)

        // Successful 2-pass import opens twice and closes both streams
        val openCountOk = AtomicInteger(0)
        val closeCountOk = AtomicInteger(0)
        val summary = backupManager.importFromStream {
            openCountOk.incrementAndGet()
            trackedStream(validPayload, closeCountOk)
        }
        assertEquals(2, openCountOk.get())
        assertEquals(2, closeCountOk.get())
        assertEquals(1, summary.subjectsCount)
        assertEquals("Novo", repo.observeSubjects(includeArchived = true).first().single().name)
        assertEquals(ThemeMode.LIGHT, settingsStore.getSettingsSync().themeMode)
        assertEquals(42, settingsStore.getSettingsSync().pomodoro.focusMinutes)
    }

    @Test
    fun m4_3_cancellation_during_copyFileToStream_propagates_cleans_temp_file_and_keeps_db_and_caller_stream() = runBlocking {
        val tempDir = File(context.cacheDir, "m4_copy_cancel_${System.nanoTime()}").apply { mkdirs() }
        try {
            val subjId = repo.saveSubject(Subject(name = "Persistente", colorToken = "primary"))
            val longNote = "N".repeat(200)
            // Seed enough rows so compact JSON exceeds 16 KB buffer -> copyFileToStream performs multiple reads.
            for (i in 1..200) {
                repo.recordSessionAndAdvanceIdempotent(
                    StudySession(
                        subjectId = subjId,
                        sourceType = SessionSourceType.FREE,
                        mode = SessionMode.FOCUS,
                        status = SessionStatus.COMPLETED,
                        startedAtMillis = 1_700_000_000_000L + i * 1_000L,
                        endedAtMillis = 1_700_000_000_500L + i * 1_000L,
                        durationSeconds = 500,
                        pomodoroCount = 1,
                        notes = longNote,
                        sessionUid = "m4-cancel-$i",
                    ),
                )
            }

            val bm = LocalBackupManager(db, settingsStore, tempDir)
            var tempFileSeen: File? = null
            bm.onBeforeCopyToOutputForTest = { file ->
                tempFileSeen = file
                assertTrue("Temp file should exceed 16 KB buffer", file.exists() && file.length() > 16 * 1024)
            }

            val enteredCopy = CountDownLatch(1)
            val allowContinue = CountDownLatch(1)
            var callerStreamClosed = false
            val writeCalls = AtomicInteger(0)
            val controlledOutput = object : OutputStream() {
                override fun write(b: Int) {
                    write(byteArrayOf(b.toByte()), 0, 1)
                }

                override fun write(b: ByteArray, off: Int, len: Int) {
                    if (writeCalls.incrementAndGet() == 1) {
                        enteredCopy.countDown()
                        allowContinue.await(5, TimeUnit.SECONDS)
                    }
                }

                override fun close() {
                    callerStreamClosed = true
                }
            }

            var caughtCancellation = false
            val job = launch(Dispatchers.IO) {
                try {
                    bm.exportToStream(controlledOutput)
                } catch (_: CancellationException) {
                    caughtCancellation = true
                }
            }

            assertTrue("Did not enter copyFileToStream in time", enteredCopy.await(10, TimeUnit.SECONDS))
            job.cancel()
            allowContinue.countDown()
            job.join()

            assertTrue("CancellationException must propagate", caughtCancellation)
            assertNotNull(tempFileSeen)
            assertFalse("Temp file must be deleted on copy cancellation", tempFileSeen!!.exists())
            assertTrue("Temp directory must have no orphan files", tempDir.listFiles().orEmpty().isEmpty())
            assertFalse("exportToStream must not close caller-owned OutputStream", callerStreamClosed)
            assertEquals("Persistente", repo.observeSubjects(includeArchived = true).first().single().name)
            assertEquals(200, db.sessionDao().observeSessionsAll().first().size)
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
