package com.example

import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.StudyRepositoryImpl
import com.example.domain.DateRange
import com.example.domain.DateUtils
import com.example.domain.MetricsPeriod
import com.example.domain.SessionMode
import com.example.domain.SessionSourceType
import com.example.domain.SessionStatus
import com.example.domain.StudySession
import com.example.domain.Subject
import com.example.ui.viewmodel.MainViewModel
import java.time.Duration
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class P4SessionKeysetPaginationTest {

    private lateinit var db: AppDatabase
    private lateinit var repo: StudyRepositoryImpl

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = AppDatabase.build(context, inMemory = true)
        repo = StudyRepositoryImpl(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun insertSession(
        subjectId: Long?,
        startedAtMillis: Long,
        notes: String = "",
        durationSeconds: Int = 1_500,
    ): Long = repo.recordSessionAndAdvance(
        StudySession(
            subjectId = subjectId,
            sourceType = SessionSourceType.FREE,
            mode = SessionMode.FOCUS,
            status = SessionStatus.COMPLETED,
            startedAtMillis = startedAtMillis,
            endedAtMillis = startedAtMillis + durationSeconds * 1_000L,
            durationSeconds = durationSeconds,
            pomodoroCount = 1,
            notes = notes,
        ),
    )

    private fun awaitCondition(timeoutMs: Long = 5_000L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20))
            if (condition()) return
            Thread.sleep(10)
        }
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue("Condition timed out after ${timeoutMs}ms", condition())
    }

    private suspend fun collectAllPages(
        range: DateRange? = null,
        subjectId: Long? = null,
        pageSize: Int = 7,
    ): List<StudySession> {
        val collected = mutableListOf<StudySession>()
        var cursorMillis: Long? = null
        var cursorId: Long? = null
        while (true) {
            val page = repo.getSessionsPage(
                range = range,
                subjectId = subjectId,
                cursorMillis = cursorMillis,
                cursorId = cursorId,
                limit = pageSize,
            )
            if (page.isEmpty()) break
            collected.addAll(page)
            if (page.size < pageSize) break
            val last = page.last()
            cursorMillis = last.startedAtMillis
            cursorId = last.id
        }
        return collected
    }

    @Test
    fun keyset_preserves_stable_ordering_on_tied_timestamps_without_duplicates_or_omissions() = runTest {
        val s1 = repo.saveSubject(Subject(name = "Direito", colorToken = "primary"))
        val s2 = repo.saveSubject(Subject(name = "Português", colorToken = "secondary"))
        val tiedTs = DateUtils.startOfDayMillis(DateUtils.todayEpochDay()) + 10_000L

        val expectedIds = mutableListOf<Long>()
        // 15 tied rows spanning multiple pages + 5 earlier + 5 later rows
        repeat(5) { idx -> expectedIds += insertSession(s1, tiedTs - 10_000L - idx * 1_000L, "old-$idx") }
        repeat(15) { idx -> expectedIds += insertSession(if (idx % 2 == 0) s1 else s2, tiedTs, "tied-$idx") }
        repeat(5) { idx -> expectedIds += insertSession(s2, tiedTs + 10_000L + idx * 1_000L, "new-$idx") }

        val fullAll = collectAllPages(pageSize = 6)
        val sortedExpected = fullAll.sortedWith(compareByDescending<StudySession> { it.startedAtMillis }.thenByDescending { it.id })
        assertEquals(25, fullAll.size)
        assertEquals(25, fullAll.map { it.id }.toSet().size)
        assertEquals(sortedExpected.map { it.id }, fullAll.map { it.id })
        assertEquals(expectedIds.toSet(), fullAll.map { it.id }.toSet())

        // Verify exact tie-break across page boundary (descending id inside tiedTs)
        val tiedOrder = fullAll.filter { it.startedAtMillis == tiedTs }.map { it.id }
        assertEquals(tiedOrder.sortedDescending(), tiedOrder)
    }

    @Test
    fun keyset_all_four_filter_combinations_match_expected_sets() = runTest {
        val s1 = repo.saveSubject(Subject(name = "Matemática", colorToken = "primary"))
        val s2 = repo.saveSubject(Subject(name = "História", colorToken = "secondary"))
        val today = DateUtils.todayEpochDay()
        val inRangeStart = DateUtils.startOfDayMillis(today - 6)
        val inRangeEnd = DateUtils.endOfDayMillis(today)
        val range = DateRange(inRangeStart, inRangeEnd)

        val idsInRangeS1 = mutableSetOf<Long>()
        val idsInRangeS2 = mutableSetOf<Long>()
        val idsOldS1 = mutableSetOf<Long>()
        val idsOldS2 = mutableSetOf<Long>()

        repeat(9) { i ->
            val ts = inRangeStart + i * 3_600_000L
            idsInRangeS1 += insertSession(s1, ts, "in-s1-$i")
            idsInRangeS2 += insertSession(s2, ts + 500L, "in-s2-$i")
        }
        repeat(8) { i ->
            val ts = DateUtils.startOfDayMillis(today - 40) + i * 3_600_000L
            idsOldS1 += insertSession(s1, ts, "old-s1-$i")
            idsOldS2 += insertSession(s2, ts + 500L, "old-s2-$i")
        }
        val freeSessionId = insertSession(null, inRangeStart + 1_000L, "free")

        val all = collectAllPages(range = null, subjectId = null, pageSize = 5)
        assertEquals(idsInRangeS1 + idsInRangeS2 + idsOldS1 + idsOldS2 + freeSessionId, all.map { it.id }.toSet())
        assertEquals(all.size, all.map { it.id }.toSet().size)

        val byRange = collectAllPages(range = range, subjectId = null, pageSize = 5)
        assertEquals(idsInRangeS1 + idsInRangeS2 + freeSessionId, byRange.map { it.id }.toSet())
        assertEquals(byRange.size, byRange.map { it.id }.toSet().size)

        val bySubject = collectAllPages(range = null, subjectId = s1, pageSize = 4)
        assertEquals(idsInRangeS1 + idsOldS1, bySubject.map { it.id }.toSet())
        assertEquals(bySubject.size, bySubject.map { it.id }.toSet().size)

        val bySubjectAndRange = collectAllPages(range = range, subjectId = s1, pageSize = 4)
        assertEquals(idsInRangeS1, bySubjectAndRange.map { it.id }.toSet())
        assertEquals(bySubjectAndRange.size, bySubjectAndRange.map { it.id }.toSet().size)
    }

    @Test
    fun mainViewModel_paginates_reconciles_mutations_and_handles_filter_switches() = runTest {
        val app = ApplicationProvider.getApplicationContext<EditalFocoApp>()
        val appRepo = app.container.repository
        val s1 = appRepo.saveSubject(Subject(name = "P4 Subj A", colorToken = "primary"))
        val s2 = appRepo.saveSubject(Subject(name = "P4 Subj B", colorToken = "secondary"))
        val base = DateUtils.startOfDayMillis(DateUtils.todayEpochDay()) + 1_000L

        // 72 sessions for s1 (3 pages of 30) and 5 for s2, all within TODAY
        repeat(72) { i ->
            appRepo.recordSessionAndAdvance(
                StudySession(
                    subjectId = s1,
                    sourceType = SessionSourceType.FREE,
                    mode = SessionMode.FOCUS,
                    status = SessionStatus.COMPLETED,
                    startedAtMillis = base + i * 100L,
                    endedAtMillis = base + i * 100L + 60_000L,
                    durationSeconds = 60,
                    notes = "s1-$i",
                ),
            )
        }
        repeat(5) { i ->
            appRepo.recordSessionAndAdvance(
                StudySession(
                    subjectId = s2,
                    sourceType = SessionSourceType.FREE,
                    mode = SessionMode.FOCUS,
                    status = SessionStatus.COMPLETED,
                    startedAtMillis = base + 10_000L + i * 100L,
                    endedAtMillis = base + 10_000L + i * 100L + 60_000L,
                    durationSeconds = 60,
                    notes = "s2-$i",
                ),
            )
        }

        val vm = MainViewModel(app)
        vm.selectMetricsPeriod(MetricsPeriod.TODAY)
        awaitCondition { !vm.sessionHistory.value.isInitialLoading && vm.sessionHistory.value.items.size == 30 }
        assertTrue(vm.sessionHistory.value.hasMore)

        // Load page 2 -> 60 items, zero duplicates
        vm.loadNextSessionsPage()
        awaitCondition { !vm.sessionHistory.value.isLoadingMore && vm.sessionHistory.value.items.size == 60 }
        assertEquals(60, vm.sessionHistory.value.items.map { it.id }.toSet().size)
        assertTrue(vm.sessionHistory.value.hasMore)

        // Load page 3 -> 77 items total, hasMore becomes false
        vm.loadNextSessionsPage()
        awaitCondition { !vm.sessionHistory.value.isLoadingMore && vm.sessionHistory.value.items.size == 77 }
        assertEquals(77, vm.sessionHistory.value.items.map { it.id }.toSet().size)
        assertFalse(vm.sessionHistory.value.hasMore)

        // Insert new session -> invalidation reconciles cleanly without duplicates
        val insertedId = appRepo.recordSessionAndAdvance(
            StudySession(
                subjectId = s1,
                sourceType = SessionSourceType.FREE,
                mode = SessionMode.FOCUS,
                status = SessionStatus.COMPLETED,
                startedAtMillis = base + 90_000L,
                endedAtMillis = base + 150_000L,
                durationSeconds = 60,
                notes = "inserted-live",
            ),
        )
        awaitCondition { vm.sessionHistory.value.items.firstOrNull()?.id == insertedId }
        assertEquals(30, vm.sessionHistory.value.items.size)
        assertEquals(30, vm.sessionHistory.value.items.map { it.id }.toSet().size)

        // Edit note -> reflected after invalidation
        vm.updateSessionNotes(insertedId, "nota-editada")
        awaitCondition { vm.sessionHistory.value.items.firstOrNull()?.notes == "nota-editada" }

        // Delete session -> removed cleanly
        vm.deleteSession(insertedId)
        awaitCondition { vm.sessionHistory.value.items.none { it.id == insertedId } }

        // Rapid filter switches -> ends cleanly on s2 (5 items, hasMore = false)
        vm.selectHistorySubjectFilter(s1)
        vm.selectHistorySubjectFilter(s2)
        awaitCondition {
            !vm.sessionHistory.value.isInitialLoading &&
                vm.sessionHistory.value.filterSubjectId == s2 &&
                vm.sessionHistory.value.items.size == 5
        }
        assertFalse(vm.sessionHistory.value.hasMore)
        assertTrue(vm.sessionHistory.value.items.all { it.subjectId == s2 })

        // Switch to ALL period -> clears stale items and matches s2
        vm.selectMetricsPeriod(MetricsPeriod.ALL)
        awaitCondition {
            !vm.sessionHistory.value.isInitialLoading &&
                vm.sessionHistory.value.items.size == 5 &&
                vm.sessionHistory.value.filterSubjectId == s2
        }
    }

    @Test
    fun explainQueryPlan_all_eight_queries_avoid_is_null_or_and_use_index() {
        val sqDb = db.openHelper.readableDatabase
        val baseSelect = """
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
        """.trimIndent()

        val queries = mapOf(
            "allFirst" to "$baseSelect ORDER BY ss.started_at_millis DESC, ss.id DESC LIMIT 31",
            "allAfter" to "$baseSelect WHERE ss.started_at_millis <= 500 AND (ss.started_at_millis < 500 OR ss.id < 50) ORDER BY ss.started_at_millis DESC, ss.id DESC LIMIT 31",
            "rangeFirst" to "$baseSelect WHERE ss.started_at_millis >= 100 AND ss.started_at_millis <= 900 ORDER BY ss.started_at_millis DESC, ss.id DESC LIMIT 31",
            "rangeAfter" to "$baseSelect WHERE ss.started_at_millis >= 100 AND ss.started_at_millis <= 900 AND ss.started_at_millis <= 500 AND (ss.started_at_millis < 500 OR ss.id < 50) ORDER BY ss.started_at_millis DESC, ss.id DESC LIMIT 31",
            "subjectFirst" to "$baseSelect WHERE ss.subject_id = 1 ORDER BY ss.started_at_millis DESC, ss.id DESC LIMIT 31",
            "subjectAfter" to "$baseSelect WHERE ss.subject_id = 1 AND ss.started_at_millis <= 500 AND (ss.started_at_millis < 500 OR ss.id < 50) ORDER BY ss.started_at_millis DESC, ss.id DESC LIMIT 31",
            "subjectRangeFirst" to "$baseSelect WHERE ss.subject_id = 1 AND ss.started_at_millis >= 100 AND ss.started_at_millis <= 900 ORDER BY ss.started_at_millis DESC, ss.id DESC LIMIT 31",
            "subjectRangeAfter" to "$baseSelect WHERE ss.subject_id = 1 AND ss.started_at_millis >= 100 AND ss.started_at_millis <= 900 AND ss.started_at_millis <= 500 AND (ss.started_at_millis < 500 OR ss.id < 50) ORDER BY ss.started_at_millis DESC, ss.id DESC LIMIT 31",
        )

        fun readPlan(sql: String): String {
            sqDb.query("EXPLAIN QUERY PLAN $sql").use { cursor ->
                val details = mutableListOf<String>()
                while (cursor.moveToNext()) {
                    details += cursor.getString(3)
                }
                return details.joinToString(" | ")
            }
        }

        queries.forEach { (name, sql) ->
            val plan = readPlan(sql)
            assertTrue("Expected index usage for $name, got: $plan", plan.contains("USING INDEX"))
            assertFalse("Unexpected full table scan on study_sessions for $name: $plan", plan.contains("SCAN ss\n") || plan.matches(Regex(".*\\bSCAN ss\\b(?! USING INDEX).*")))
        }
    }
}
