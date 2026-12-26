package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.SessionAndReviewRepositoryHelper
import com.example.data.StudyRepositoryImpl
import com.example.domain.DateUtils
import com.example.domain.MetricsPeriod
import com.example.domain.SessionMode
import com.example.domain.SessionSourceType
import com.example.domain.SessionStatus
import com.example.domain.StudySession
import com.example.domain.StudyStreakCalculator
import com.example.domain.Subject
import com.example.domain.SubjectMetric
import java.util.Calendar
import java.util.TimeZone
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class P1MetricsAndStreakTest {

    private lateinit var db: AppDatabase
    private lateinit var repo: StudyRepositoryImpl
    private lateinit var helper: SessionAndReviewRepositoryHelper

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = AppDatabase.build(context, inMemory = true)
        repo = StudyRepositoryImpl(db)
        helper = SessionAndReviewRepositoryHelper(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun insertSession(
        subjectId: Long?,
        startedAtMillis: Long,
        durationSeconds: Int = 1_500,
        mode: SessionMode = SessionMode.FOCUS,
        status: SessionStatus = SessionStatus.COMPLETED,
        pomodoroCount: Int = if (mode == SessionMode.FOCUS && status == SessionStatus.COMPLETED) 1 else 0,
        notes: String = "",
    ): Long {
        return repo.recordSessionAndAdvanceIdempotent(
            StudySession(
                subjectId = subjectId,
                sourceType = SessionSourceType.FREE,
                mode = mode,
                status = status,
                startedAtMillis = startedAtMillis,
                endedAtMillis = startedAtMillis + durationSeconds * 1_000L,
                durationSeconds = durationSeconds,
                pomodoroCount = pomodoroCount,
                notes = notes,
            ),
        ).sessionId
    }

    private fun localMillis(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
        second: Int,
        millis: Int = 0,
        tz: TimeZone,
    ): Long {
        val cal = Calendar.getInstance(tz)
        cal.set(year, month - 1, day, hour, minute, second)
        cal.set(Calendar.MILLISECOND, millis)
        return cal.timeInMillis
    }

    @Test
    fun `SQL metrics aggregation matches manual reference across all periods and subject edge cases`() = runTest {
        val subA = repo.saveSubject(Subject(name = "Constitucional", colorToken = "tertiary"))
        val subB = repo.saveSubject(Subject(name = "Português", colorToken = "primary"))
        val today = DateUtils.todayEpochDay()
        val noonToday = DateUtils.combineDateAndTimeMillis(today, 12 * 60)
        val noon5DaysAgo = DateUtils.combineDateAndTimeMillis(today - 5, 12 * 60)
        val noon20DaysAgo = DateUtils.combineDateAndTimeMillis(today - 20, 12 * 60)
        val noon60DaysAgo = DateUtils.combineDateAndTimeMillis(today - 60, 12 * 60)

        insertSession(subA, noonToday, 1_500, SessionMode.FOCUS, SessionStatus.COMPLETED, 1)
        insertSession(subA, noonToday + 1_000L, 600, SessionMode.FOCUS, SessionStatus.INTERRUPTED, 0)
        insertSession(subB, noonToday + 2_000L, 900, SessionMode.FOCUS, SessionStatus.MANUAL, 0)
        insertSession(null, noonToday + 3_000L, 1_200, SessionMode.FOCUS, SessionStatus.COMPLETED, 1)
        // Must be excluded from metrics:
        insertSession(subA, noonToday + 4_000L, 300, SessionMode.SHORT_BREAK, SessionStatus.COMPLETED, 0)
        insertSession(subB, noonToday + 5_000L, 900, SessionMode.LONG_BREAK, SessionStatus.COMPLETED, 0)
        insertSession(subB, noon5DaysAgo, 1_800, SessionMode.FOCUS, SessionStatus.COMPLETED, 2)
        insertSession(subA, noon20DaysAgo, 3_600, SessionMode.FOCUS, SessionStatus.COMPLETED, 2)
        insertSession(null, noon60DaysAgo, 2_400, SessionMode.FOCUS, SessionStatus.COMPLETED, 1)

        val expectedByPeriod = mapOf(
            MetricsPeriod.TODAY to Triple(4_200, 2, listOf(
                Triple(subA, "tertiary", 2_100),
                Triple(null, "secondary", 1_200),
                Triple(subB, "primary", 900),
            )),
            MetricsPeriod.DAYS_7 to Triple(6_000, 4, listOf(
                Triple(subB, "primary", 2_700),
                Triple(subA, "tertiary", 2_100),
                Triple(null, "secondary", 1_200),
            )),
            MetricsPeriod.DAYS_30 to Triple(9_600, 6, listOf(
                Triple(subA, "tertiary", 5_700),
                Triple(subB, "primary", 2_700),
                Triple(null, "secondary", 1_200),
            )),
            MetricsPeriod.ALL to Triple(12_000, 7, listOf(
                Triple(subA, "tertiary", 5_700),
                Triple(null, "secondary", 3_600),
                Triple(subB, "primary", 2_700),
            )),
        )

        expectedByPeriod.forEach { (period, expected) ->
            val metrics = repo.computeMetrics(period)
            assertEquals("totalFocusedSeconds for $period", expected.first, metrics.totalFocusedSeconds)
            assertEquals("totalPomodoros for $period", expected.second, metrics.totalPomodoros)
            assertEquals("streak ignores period $period", 1, metrics.currentStreakDays)
            assertEquals("subject count for $period", expected.third.size, metrics.bySubject.size)
            expected.third.forEachIndexed { idx, (subId, token, secs) ->
                val actual: SubjectMetric = metrics.bySubject[idx]
                assertEquals("subjectId at $idx ($period)", subId, actual.subjectId)
                assertEquals("colorToken at $idx ($period)", token, actual.colorToken)
                assertEquals("seconds at $idx ($period)", secs, actual.totalSeconds)
                if (subId == null) {
                    assertEquals("Sem disciplina", actual.subjectName)
                }
            }
            val shareSum = metrics.bySubject.sumOf { it.sharePercent.toDouble() }
            assertEquals(1.0, shareSum, 1e-4)
        }
    }

    @Test
    fun `streak matches reference across timezones DST leap year midnight ties and future rows`() = runTest {
        val scenarios = listOf(
            // UTC near-midnight rollover (23:59:59.999 vs 00:00:00.000)
            Triple("UTC", DateUtils.toEpochDay(2025, 1, 1), listOf(
                localMillis(2025, 1, 2, 12, 0, 0, tz = TimeZone.getTimeZone("UTC")), // future day ignored
                localMillis(2025, 1, 1, 0, 0, 0, 0, TimeZone.getTimeZone("UTC")),
                localMillis(2024, 12, 31, 23, 59, 59, 999, TimeZone.getTimeZone("UTC")),
                localMillis(2024, 12, 30, 10, 0, 0, tz = TimeZone.getTimeZone("UTC")),
                localMillis(2024, 12, 30, 10, 0, 0, tz = TimeZone.getTimeZone("UTC")), // exact tie
                localMillis(2024, 12, 28, 12, 0, 0, tz = TimeZone.getTimeZone("UTC")), // gap at Dec 29
            )),
            // Leap year 2024-02-29 -> 2024-03-01
            Triple("America/Sao_Paulo", DateUtils.toEpochDay(2024, 3, 1), listOf(
                localMillis(2024, 3, 1, 0, 15, 0, tz = TimeZone.getTimeZone("America/Sao_Paulo")),
                localMillis(2024, 2, 29, 23, 45, 0, tz = TimeZone.getTimeZone("America/Sao_Paulo")),
                localMillis(2024, 2, 28, 22, 0, 0, tz = TimeZone.getTimeZone("America/Sao_Paulo")),
            )),
            // DST spring-forward (23h day) in America/New_York (2025-03-09)
            Triple("America/New_York", DateUtils.toEpochDay(2025, 3, 10), listOf(
                localMillis(2025, 3, 10, 0, 30, 0, tz = TimeZone.getTimeZone("America/New_York")),
                localMillis(2025, 3, 9, 23, 30, 0, tz = TimeZone.getTimeZone("America/New_York")),
                localMillis(2025, 3, 8, 23, 59, 59, 999, TimeZone.getTimeZone("America/New_York")),
            )),
            // DST fall-back (25h day) in America/New_York (2025-11-02)
            Triple("America/New_York", DateUtils.toEpochDay(2025, 11, 3), listOf(
                localMillis(2025, 11, 3, 1, 0, 0, tz = TimeZone.getTimeZone("America/New_York")),
                localMillis(2025, 11, 2, 23, 59, 0, tz = TimeZone.getTimeZone("America/New_York")),
                localMillis(2025, 11, 1, 0, 5, 0, tz = TimeZone.getTimeZone("America/New_York")),
            )),
            // Pacific/Auckland no study today, yesterday alive -> streak starts from yesterday
            Triple("Pacific/Auckland", DateUtils.toEpochDay(2025, 6, 15), listOf(
                localMillis(2025, 6, 14, 23, 50, 0, tz = TimeZone.getTimeZone("Pacific/Auckland")),
                localMillis(2025, 6, 14, 7, 0, 0, tz = TimeZone.getTimeZone("Pacific/Auckland")),
                localMillis(2025, 6, 13, 18, 0, 0, tz = TimeZone.getTimeZone("Pacific/Auckland")),
                localMillis(2025, 6, 11, 18, 0, 0, tz = TimeZone.getTimeZone("Pacific/Auckland")),
            )),
        )

        for ((tzId, todayDay, timestamps) in scenarios) {
            db.clearAllTables()
            val tz = TimeZone.getTimeZone(tzId)
            timestamps.forEach { ts ->
                insertSession(null, ts, 600, SessionMode.FOCUS, SessionStatus.COMPLETED)
            }
            // Add excluded sessions on adjacent days that must NOT affect streak
            val excludedMillis = DateUtils.combineDateAndTimeMillis(todayDay, 9 * 60, tz)
            insertSession(null, excludedMillis, 600, SessionMode.FOCUS, SessionStatus.MANUAL)
            insertSession(null, excludedMillis, 300, SessionMode.SHORT_BREAK, SessionStatus.COMPLETED)

            val expectedDays = timestamps.map { DateUtils.todayEpochDay(it, tz) }.toSet()
            val expected = StudyStreakCalculator.calculate(expectedDays, todayDay)
            val actualFull = helper.computeStreak(todayDay, tz, batchSize = 256)
            val actualTinyBatch = helper.computeStreak(todayDay, tz, batchSize = 1)
            assertEquals("Full batch mismatch for $tzId", expected, actualFull)
            assertEquals("Batch size 1 mismatch for $tzId", expected, actualTinyBatch)
        }
    }

    @Test
    fun `streak traverses multiple keyset batches beyond fixed limits without truncation`() = runTest {
        val tz = TimeZone.getTimeZone("UTC")
        val today = DateUtils.toEpochDay(2026, 6, 1)
        val totalDays = 600
        val sqlite = db.openHelper.writableDatabase
        sqlite.beginTransaction()
        try {
            for (offset in 0 until totalDays) {
                val ts = DateUtils.combineDateAndTimeMillis(today - offset, 12 * 60, tz)
                // Insert 2 sessions on every day (one tied at same millis) to force multi-batch pagination
                sqlite.execSQL(
                    "INSERT INTO study_sessions (source_type, mode, status, started_at_millis, ended_at_millis, duration_seconds, pomodoro_count, notes, pending_post_summary) VALUES ('FREE', 'FOCUS', 'COMPLETED', ?, ?, 600, 1, '', 0)",
                    arrayOf<Any>(ts, ts + 600_000L),
                )
                sqlite.execSQL(
                    "INSERT INTO study_sessions (source_type, mode, status, started_at_millis, ended_at_millis, duration_seconds, pomodoro_count, notes, pending_post_summary) VALUES ('FREE', 'FOCUS', 'INTERRUPTED', ?, ?, 300, 0, '', 0)",
                    arrayOf<Any>(ts, ts + 300_000L),
                )
            }
            sqlite.setTransactionSuccessful()
        } finally {
            sqlite.endTransaction()
        }

        assertEquals(totalDays, helper.computeStreak(today, tz, batchSize = 256))
        assertEquals(totalDays, helper.computeStreak(today, tz, batchSize = 7))
    }

    @Test
    fun `observeMetricsInvalidation emits on session insert edit delete and subject rename or recolor`() = kotlinx.coroutines.runBlocking {
        val events = java.util.concurrent.CopyOnWriteArrayList<Unit>()
        val collector = launch(kotlinx.coroutines.Dispatchers.IO) {
            repo.observeMetricsInvalidation()
                .take(6)
                .toList(events)
        }

        suspend fun awaitEvents(count: Int) {
            withTimeout(5_000L) {
                while (events.size < count) kotlinx.coroutines.delay(15L)
            }
        }

        awaitEvents(1)

        val subId = repo.saveSubject(Subject(name = "Direito Civil", colorToken = "primary"))
        awaitEvents(2)

        val sessionId = insertSession(subId, DateUtils.combineDateAndTimeMillis(DateUtils.todayEpochDay(), 10 * 60), 1_500)
        awaitEvents(3)

        // Room DAO update (simulates edit)
        repo.updateSessionNotes(sessionId, "Editada")
        awaitEvents(4)

        // Subject rename & color token change
        repo.saveSubject(Subject(id = subId, name = "Civil Atualizado", colorToken = "tertiary"))
        awaitEvents(5)

        repo.deleteSession(sessionId)
        awaitEvents(6)

        collector.join()
        assertEquals(6, events.size)
        val afterDelete = repo.computeMetrics(MetricsPeriod.ALL)
        assertEquals(0, afterDelete.totalFocusedSeconds)
    }

    @Test
    fun `EXPLAIN QUERY PLAN confirms no IS NULL OR and documents plans on v5 schema`() {
        val sqlite = db.openHelper.readableDatabase
        fun explain(sql: String): String {
            val sb = StringBuilder()
            sqlite.query("EXPLAIN QUERY PLAN $sql").use { c ->
                while (c.moveToNext()) {
                    sb.append(c.getString(3)).append(" | ")
                }
            }
            return sb.toString()
        }

        val eqpMetricsAll = explain(
            """
            SELECT ss.subject_id, s.name, s.color_token, COALESCE(SUM(ss.duration_seconds), 0), COALESCE(SUM(ss.pomodoro_count), 0)
            FROM study_sessions ss LEFT JOIN subjects s ON s.id = ss.subject_id
            WHERE ss.mode = 'FOCUS' AND ss.status IN ('COMPLETED', 'MANUAL', 'INTERRUPTED')
            GROUP BY ss.subject_id ORDER BY 4 DESC, ss.subject_id ASC
            """.trimIndent(),
        )
        val eqpMetricsRange = explain(
            """
            SELECT ss.subject_id, s.name, s.color_token, COALESCE(SUM(ss.duration_seconds), 0), COALESCE(SUM(ss.pomodoro_count), 0)
            FROM study_sessions ss LEFT JOIN subjects s ON s.id = ss.subject_id
            WHERE ss.mode = 'FOCUS' AND ss.status IN ('COMPLETED', 'MANUAL', 'INTERRUPTED')
              AND ss.started_at_millis >= 1000 AND ss.started_at_millis <= 2000
            GROUP BY ss.subject_id ORDER BY 4 DESC, ss.subject_id ASC
            """.trimIndent(),
        )
        val eqpStreakFirst = explain(
            """
            SELECT id, started_at_millis FROM study_sessions
            WHERE mode = 'FOCUS' AND status IN ('COMPLETED', 'INTERRUPTED')
            ORDER BY started_at_millis DESC, id DESC LIMIT 256
            """.trimIndent(),
        )
        val eqpStreakAfter = explain(
            """
            SELECT id, started_at_millis FROM study_sessions
            WHERE mode = 'FOCUS' AND status IN ('COMPLETED', 'INTERRUPTED')
              AND started_at_millis <= 2000 AND (started_at_millis < 2000 OR id < 50)
            ORDER BY started_at_millis DESC, id DESC LIMIT 256
            """.trimIndent(),
        )

        println("P1 EQP metricsAll: $eqpMetricsAll")
        println("P1 EQP metricsRange: $eqpMetricsRange")
        println("P1 EQP streakFirst: $eqpStreakFirst")
        println("P1 EQP streakAfter: $eqpStreakAfter")

        assertTrue("Expected index SEARCH on range metrics: $eqpMetricsRange", eqpMetricsRange.contains("SEARCH"))
        assertTrue("Expected index SEARCH on streakAfter: $eqpStreakAfter", eqpStreakAfter.contains("SEARCH"))
        assertFalse(eqpMetricsAll.contains("IS NULL"))
        assertFalse(eqpMetricsRange.contains("IS NULL"))
    }
}
