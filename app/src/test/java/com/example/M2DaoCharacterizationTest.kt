package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.CycleItemEntity
import com.example.data.ReviewTaskEntity
import com.example.data.ScheduleBlockEntity
import com.example.data.StudyCycleEntity
import com.example.data.StudySessionEntity
import com.example.data.SubjectEntity
import com.example.data.TopicEntity
import com.example.data.WeeklyScheduleEntity
import com.example.domain.ReviewStatus
import com.example.domain.SessionMode
import com.example.domain.SessionStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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

/**
 * M2 characterization tests covering ScheduleDao, CycleDao, and direct
 * mutation/query gaps in ReviewDao and SessionDao before splitting PlanAndSessionDaos.kt.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class M2DaoCharacterizationTest {

    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = AppDatabase.build(context, inMemory = true)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun insertSubject(name: String, colorToken: String = "primary"): Long =
        db.subjectDao().insert(SubjectEntity(name = name, nameKey = name.lowercase(), colorToken = colorToken))

    @Test
    fun `ScheduleDao CRUD ordering activation nextSortOrder and cascade delete`() = runBlocking {
        val dao = db.scheduleDao()
        val mathId = insertSubject("Matemática", "#112233")
        val lawId = insertSubject("Constitucional", "#445566")

        val schedB = dao.insertSchedule(WeeklyScheduleEntity(name = "Beta", isActive = false))
        val schedA = dao.insertSchedule(WeeklyScheduleEntity(name = "Alfa", isActive = false))
        val schedC = dao.insertSchedule(WeeklyScheduleEntity(name = "Gama", isActive = true))

        assertEquals(listOf("Gama", "Alfa", "Beta"), dao.observeSchedules().first().map { it.name })
        assertEquals(schedC, dao.observeActiveSchedule().first()?.id)
        assertEquals("Alfa", dao.getScheduleByIdSync(schedA)?.name)

        dao.updateSchedule(WeeklyScheduleEntity(id = schedB, name = "Beta Atualizada", isActive = false))
        assertEquals("Beta Atualizada", dao.getScheduleByIdSync(schedB)?.name)

        dao.deactivateAllSchedules()
        assertNull(dao.observeActiveSchedule().first())
        dao.activateSchedule(schedA)
        assertEquals(schedA, dao.observeActiveSchedule().first()?.id)
        assertEquals(listOf("Alfa", "Beta Atualizada", "Gama"), dao.observeSchedules().first().map { it.name })

        // nextSortOrder is scoped by (scheduleId, dayOfWeek).
        assertEquals(0, dao.nextSortOrder(schedA, dayOfWeek = 1))
        val bUntimed1 = dao.insertBlock(
            ScheduleBlockEntity(
                scheduleId = schedA,
                dayOfWeek = 1,
                subjectId = mathId,
                targetMinutes = 60,
                startTimeMinutes = null,
                sortOrder = dao.nextSortOrder(schedA, 1),
            ),
        )
        assertEquals(1, dao.nextSortOrder(schedA, dayOfWeek = 1))
        assertEquals(0, dao.nextSortOrder(schedA, dayOfWeek = 2))

        val bLate = dao.insertBlock(
            ScheduleBlockEntity(
                scheduleId = schedA,
                dayOfWeek = 1,
                subjectId = lawId,
                targetMinutes = 45,
                startTimeMinutes = 600,
                sortOrder = dao.nextSortOrder(schedA, 1),
            ),
        )
        val bEarly = dao.insertBlock(
            ScheduleBlockEntity(
                scheduleId = schedA,
                dayOfWeek = 1,
                subjectId = mathId,
                targetMinutes = 30,
                startTimeMinutes = 480,
                sortOrder = dao.nextSortOrder(schedA, 1),
            ),
        )
        val bDay2 = dao.insertBlock(
            ScheduleBlockEntity(
                scheduleId = schedA,
                dayOfWeek = 2,
                subjectId = lawId,
                targetMinutes = 90,
                startTimeMinutes = null,
                sortOrder = dao.nextSortOrder(schedA, 2),
            ),
        )

        // Ordering: dayOfWeek ASC, timed before NULL, start_time_minutes ASC, sort_order ASC, id ASC.
        val expectedOrder = listOf(bEarly, bLate, bUntimed1, bDay2)
        assertEquals(expectedOrder, dao.getBlocksSync(schedA).map { it.id })
        assertEquals(expectedOrder, dao.observeBlocks(schedA).first().map { it.id })
        assertEquals("Matemática", dao.getBlocksSync(schedA).first().subjectName)
        assertEquals("#112233", dao.getBlocksSync(schedA).first().subjectColorToken)

        dao.updateBlock(
            ScheduleBlockEntity(
                id = bUntimed1,
                scheduleId = schedA,
                dayOfWeek = 1,
                subjectId = lawId,
                targetMinutes = 50,
                startTimeMinutes = 420,
                sortOrder = 0,
            ),
        )
        assertEquals(listOf(bUntimed1, bEarly, bLate, bDay2), dao.getBlocksSync(schedA).map { it.id })
        assertEquals(50, dao.getBlocksSync(schedA).first().targetMinutes)

        dao.deleteBlock(bLate)
        assertEquals(listOf(bUntimed1, bEarly, bDay2), dao.observeBlocks(schedA).first().map { it.id })

        // Deleting schedule cascades to remaining blocks.
        dao.deleteSchedule(schedA)
        assertNull(dao.getScheduleByIdSync(schedA))
        assertTrue(dao.getBlocksSync(schedA).isEmpty())
    }

    @Test
    fun `CycleDao activation pointer item reorder accumulated and cascade delete`() = runBlocking {
        val dao = db.cycleDao()
        val s1 = insertSubject("Português", "#AA0000")
        val s2 = insertSubject("Administrativo", "#00AA00")

        val cB = dao.insertCycle(StudyCycleEntity(name = "Ciclo B", isActive = false))
        val cA = dao.insertCycle(StudyCycleEntity(name = "Ciclo A", isActive = true))

        assertEquals(listOf("Ciclo A", "Ciclo B"), dao.observeCycles().first().map { it.name })
        assertEquals(cA, dao.observeActiveCycle().first()?.id)

        dao.deactivateAllCycles()
        assertNull(dao.observeActiveCycle().first())
        dao.activateCycle(cB)
        assertEquals(cB, dao.observeActiveCycle().first()?.id)
        assertEquals(listOf("Ciclo B", "Ciclo A"), dao.observeCycles().first().map { it.name })

        dao.updateCycle(StudyCycleEntity(id = cB, name = "Ciclo B2", isActive = true, currentIndex = 1, completedLaps = 2))
        dao.updatePointer(cB, index = 0, lapIncrement = 1)
        val updatedCycle = dao.getCycleByIdSync(cB)
        assertNotNull(updatedCycle)
        assertEquals("Ciclo B2", updatedCycle?.name)
        assertEquals(0, updatedCycle?.currentIndex)
        assertEquals(3, updatedCycle?.completedLaps)

        assertEquals(0, dao.nextSortOrder(cB))
        val i1 = dao.insertItem(CycleItemEntity(cycleId = cB, subjectId = s1, targetMinutes = 60, sortOrder = dao.nextSortOrder(cB)))
        assertEquals(1, dao.nextSortOrder(cB))
        val i2 = dao.insertItem(CycleItemEntity(cycleId = cB, subjectId = s2, targetMinutes = 90, sortOrder = dao.nextSortOrder(cB)))

        assertEquals(listOf(i1, i2), dao.observeItems(cB).first().map { it.id })
        assertEquals("Português", dao.getItemsSync(cB).first().subjectName)
        assertEquals(60, dao.getItemByIdSync(i1)?.targetMinutes)

        dao.updateItemAccumulated(i1, 45)
        assertEquals(45, dao.getItemByIdSync(i1)?.accumulatedMinutes)

        dao.updateItem(CycleItemEntity(id = i1, cycleId = cB, subjectId = s1, targetMinutes = 120, accumulatedMinutes = 45, sortOrder = 0))
        assertEquals(120, dao.getItemByIdSync(i1)?.targetMinutes)

        // Reorder i1 after i2 and confirm both sync and Flow views reflect new order.
        dao.updateItemOrder(i1, order = 5)
        dao.updateItemOrder(i2, order = 1)
        assertEquals(listOf(i2, i1), dao.getItemsSync(cB).map { it.id })
        assertEquals(listOf(i2, i1), dao.observeItems(cB).first().map { it.id })

        dao.deleteItem(i2)
        assertEquals(listOf(i1), dao.getItemsSync(cB).map { it.id })

        dao.deleteCycle(cB)
        assertNull(dao.getCycleByIdSync(cB))
        assertTrue(dao.getItemsSync(cB).isEmpty())
    }

    @Test
    fun `ReviewDao direct counts dueDate status transition and delete`() = runBlocking {
        val dao = db.reviewDao()
        val subjectId = insertSubject("Penal")
        val topicId = db.topicDao().insert(TopicEntity(subjectId = subjectId, title = "Tipicidade"))

        val t1 = dao.insertTaskIgnore(
            ReviewTaskEntity(topicId = topicId, subjectId = subjectId, dueDateEpochDay = 100L, stageIndex = 0, intervalDays = 1),
        )
        val t2 = dao.insertTaskIgnore(
            ReviewTaskEntity(topicId = topicId, subjectId = subjectId, dueDateEpochDay = 110L, stageIndex = 1, intervalDays = 10),
        )

        assertEquals(1, dao.getPendingCountSync(upToEpochDay = 100L))
        assertEquals(2, dao.observePendingCount(upToEpochDay = 110L).first())

        dao.updateTaskDueDate(t2, newDueDay = 99L)
        assertEquals(2, dao.getPendingCountSync(upToEpochDay = 100L))

        assertEquals(1, dao.completeTaskIfPending(t1, completedAt = 5_000L))
        assertEquals(0, dao.completeTaskIfPending(t1, completedAt = 6_000L))
        assertEquals(ReviewStatus.COMPLETED, dao.getTaskByIdSync(t1)?.status)
        assertEquals(5_000L, dao.getTaskByIdSync(t1)?.completedAtMillis)

        dao.updateTaskStatus(t2, ReviewStatus.SKIPPED, completedAt = 7_000L)
        assertEquals(ReviewStatus.SKIPPED, dao.getTaskByIdSync(t2)?.status)
        assertEquals(0, dao.getPendingCountSync(upToEpochDay = 200L))

        dao.deleteTaskById(t2)
        assertNull(dao.getTaskByIdSync(t2))
    }

    @Test
    fun `SessionDao direct uid lookup range query postSummary and notes mutations`() = runBlocking {
        val dao = db.sessionDao()
        val subjectId = insertSubject("Civil")

        val s1 = dao.insertIgnore(
            StudySessionEntity(
                subjectId = subjectId,
                mode = SessionMode.FOCUS,
                status = SessionStatus.COMPLETED,
                startedAtMillis = 1_000L,
                endedAtMillis = 2_000L,
                durationSeconds = 600,
                pomodoroCount = 1,
                sessionUid = "uid-1",
                pendingPostSummary = true,
            ),
        )
        assertEquals(-1L, dao.insertIgnore(
            StudySessionEntity(
                subjectId = subjectId,
                mode = SessionMode.FOCUS,
                status = SessionStatus.COMPLETED,
                startedAtMillis = 3_000L,
                endedAtMillis = 4_000L,
                durationSeconds = 600,
                pomodoroCount = 1,
                sessionUid = "uid-1",
                pendingPostSummary = false,
            ),
        ))
        val s2 = dao.insert(
            StudySessionEntity(
                subjectId = subjectId,
                mode = SessionMode.FOCUS,
                status = SessionStatus.COMPLETED,
                startedAtMillis = 5_000L,
                endedAtMillis = 6_000L,
                durationSeconds = 900,
                pomodoroCount = 1,
                sessionUid = "uid-2",
                pendingPostSummary = true,
            ),
        )

        assertEquals(s1, dao.findBySessionUid("uid-1")?.id)
        assertNull(dao.findBySessionUid("missing"))
        assertEquals(listOf(s1), dao.observeSessionsInRange(500L, 2_500L).first().map { it.id })

        dao.completePostSummary(s1, "Resumo salvo")
        val afterComplete = dao.findBySessionUid("uid-1")
        assertEquals("Resumo salvo", afterComplete?.notes)
        assertFalse(afterComplete?.pendingPostSummary ?: true)

        dao.updateNotes(s1, "Nota editada")
        assertEquals("Nota editada", dao.findBySessionUid("uid-1")?.notes)

        dao.clearPendingPostSummary(s2)
        assertFalse(dao.findBySessionUid("uid-2")?.pendingPostSummary ?: true)

        dao.deleteById(s2)
        assertNull(dao.findBySessionUid("uid-2"))
    }
}
