package com.example

import com.example.blocker.DnsPacketCodec
import com.example.domain.ActiveTimerSnapshot
import com.example.domain.CycleItem
import com.example.domain.CycleProgressionCalculator
import com.example.domain.DateUtils
import com.example.domain.DomainNormalizer
import com.example.domain.DomainValidationException
import com.example.domain.PomodoroConfig
import com.example.domain.PomodoroValidation
import com.example.domain.ReviewSequenceCalculator
import com.example.domain.SessionMode
import com.example.domain.StudyStreakCalculator
import com.example.domain.TimerRecoveryCalculator
import com.example.domain.TimerStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainLogicTest {

    @Test
    fun `domain normalization strips scheme www port and path`() {
        assertEquals("instagram.com", DomainNormalizer.normalizeDomain("HTTPS://WWW.Instagram.com:443/reels/?hl=pt"))
        assertEquals("youtube.com", DomainNormalizer.normalizeDomain("www.youtube.com/watch?v=123"))
        assertTrue(DomainNormalizer.isValidDomain("m.youtube.com"))
        assertFalse(DomainNormalizer.isValidDomain("invalid"))
    }

    @Test
    fun `domain rule matching enforces subdomain boundaries`() {
        assertTrue(DomainNormalizer.matchesDomainRule("instagram.com", "instagram.com"))
        assertTrue(DomainNormalizer.matchesDomainRule("m.instagram.com", "instagram.com"))
        assertFalse(DomainNormalizer.matchesDomainRule("notinstagram.com", "instagram.com"))
        assertFalse(DomainNormalizer.matchesDomainRule("my-instagram.com", "instagram.com"))
    }

    @Test
    fun `custom review intervals parse distinct sorted integers and reject invalid values`() {
        assertEquals(listOf(1, 4, 10, 21), DomainNormalizer.parseIntervalsCsv("10, 1, 4, 21, 4"))
        val failed = runCatching { DomainNormalizer.parseIntervalsCsv("0, abc") }.exceptionOrNull()
        assertTrue(failed is DomainValidationException)
    }

    @Test
    fun `CT047 CT049 CT050 CT051 ReviewSequenceCalculator enforces 12 options stage 0 progression and repeat last`() {
        val day0 = DateUtils.toEpochDay(2026, 6, 1)
        assertEquals(listOf(1, 3, 5, 7, 10, 14, 20, 28, 30, 60, 90, 120), ReviewSequenceCalculator.OPTIONS)
        assertEquals("1,7,28,60", ReviewSequenceCalculator.formatIntervalsCsv(listOf(60, 1, 7, 7, 28, 15, 2)))
        assertEquals("1,7,30,60", ReviewSequenceCalculator.resolveMigratedIntervalsCsv("1,7,15,30,60"))
        assertEquals("1,7,28,60", ReviewSequenceCalculator.resolveMigratedIntervalsCsv("2,15"))
        assertEquals("1,7,28,60", ReviewSequenceCalculator.resolveMigratedIntervalsCsv(""))

        // CT049: First review always uses stage_index = 0 and reference + L[0]
        val first = ReviewSequenceCalculator.initialDraft("1,7,28,60", day0)!!
        assertEquals(0, first.stageIndex)
        assertEquals(1, first.intervalDays)
        assertEquals(day0 + 1, first.dueDateEpochDay)

        // CT050: Actual completion delay shifts subsequent review dates
        val rev2 = ReviewSequenceCalculator.nextDraftAfterCompletion("1,7,28,60", completedStageIndex = 0, completionEpochDay = day0 + 3)!!
        assertEquals(1, rev2.stageIndex)
        assertEquals(7, rev2.intervalDays)
        assertEquals(day0 + 10, rev2.dueDateEpochDay)

        val rev3 = ReviewSequenceCalculator.nextDraftAfterCompletion("1,7,28,60", completedStageIndex = 1, completionEpochDay = day0 + 10)!!
        assertEquals(2, rev3.stageIndex)
        assertEquals(28, rev3.intervalDays)
        assertEquals(day0 + 38, rev3.dueDateEpochDay)

        val rev4 = ReviewSequenceCalculator.nextDraftAfterCompletion("1,7,28,60", completedStageIndex = 2, completionEpochDay = day0 + 38)!!
        assertEquals(3, rev4.stageIndex)
        assertEquals(60, rev4.intervalDays)
        assertEquals(day0 + 98, rev4.dueDateEpochDay)

        // CT051: Infinite repeat of last interval including single-item list [30]
        val repeated = ReviewSequenceCalculator.nextDraftAfterCompletion("1,7,28", completedStageIndex = 4, completionEpochDay = day0 + 100)!!
        assertEquals(5, repeated.stageIndex)
        assertEquals(28, repeated.intervalDays)
        assertEquals(day0 + 128, repeated.dueDateEpochDay)

        val single = ReviewSequenceCalculator.nextDraftAfterCompletion("30", completedStageIndex = 2, completionEpochDay = day0 + 60)!!
        assertEquals(3, single.stageIndex)
        assertEquals(30, single.intervalDays)
        assertEquals(day0 + 90, single.dueDateEpochDay)

        // CT053: substitution, reduction, expansion, and empty list returning null before L.last()
        val replaced = ReviewSequenceCalculator.nextDraftAfterCompletion("3,10,30,90", completedStageIndex = 0, completionEpochDay = day0)!!
        assertEquals(1, replaced.stageIndex)
        assertEquals(10, replaced.intervalDays)

        val reduced = ReviewSequenceCalculator.nextDraftAfterCompletion("1,30", completedStageIndex = 2, completionEpochDay = day0)!!
        assertEquals(3, reduced.stageIndex)
        assertEquals(30, reduced.intervalDays)

        val expanded = ReviewSequenceCalculator.nextDraftAfterCompletion("1,3,7,14,30,60", completedStageIndex = 2, completionEpochDay = day0)!!
        assertEquals(3, expanded.stageIndex)
        assertEquals(14, expanded.intervalDays)

        assertEquals(null, ReviewSequenceCalculator.initialDraft("", day0))
        assertEquals(null, ReviewSequenceCalculator.nextDraftAfterCompletion("", completedStageIndex = 2, completionEpochDay = day0))
    }

    @Test
    fun `RN016 study streak calculator handles today yesterday gaps and empty history`() {
        val today = 20_500L
        assertEquals(0, StudyStreakCalculator.calculate(emptySet(), today))
        assertEquals(3, StudyStreakCalculator.calculate(setOf(today, today - 1, today - 2), today))
        assertEquals(2, StudyStreakCalculator.calculate(setOf(today - 1, today - 2), today))
        assertEquals(0, StudyStreakCalculator.calculate(setOf(today - 2, today - 3), today))
        assertEquals(1, StudyStreakCalculator.calculate(setOf(today, today - 2, today - 3), today))
    }

    @Test
    fun `cycle progression resets item progress and advances modulo on completion`() {
        val items = listOf(
            CycleItem(id = 1, cycleId = 1, subjectId = 1, targetMinutes = 50, accumulatedMinutes = 30),
            CycleItem(id = 2, cycleId = 1, subjectId = 2, targetMinutes = 50, accumulatedMinutes = 0),
        )
        val first = CycleProgressionCalculator.calculateNext(items, currentIndex = 0, completedItemId = 1, addedMinutes = 25)
        assertNotNull(first)
        assertTrue(first!!.advanced)
        assertEquals(0, first.newAccumulatedMinutes)
        assertEquals(1, first.nextIndex)
        assertEquals(0, first.completedLapIncrement)

        val wrap = CycleProgressionCalculator.calculateNext(items, currentIndex = 1, completedItemId = 2, addedMinutes = 60)
        assertNotNull(wrap)
        assertTrue(wrap!!.advanced)
        assertEquals(0, wrap.nextIndex)
        assertEquals(1, wrap.completedLapIncrement)
    }

    @Test
    fun `timer recovery uses monotonic clock on same boot and wall clock after reboot`() {
        val snap = ActiveTimerSnapshot(
            status = TimerStatus.RUNNING,
            mode = SessionMode.FOCUS,
            targetDurationMillis = 1_500_000L,
            startedAtWallClockMillis = 10_000L,
            segmentStartElapsedMillis = 50_000L,
            segmentStartWallClockMillis = 10_000L,
            targetEndElapsedMillis = 1_550_000L,
            targetEndWallClockMillis = 1_510_000L,
            bootCount = 3,
        )

        val sameBoot = TimerRecoveryCalculator.reconcile(
            snapshot = snap,
            currentWallClockMillis = 510_000L,
            currentElapsedRealtimeMillis = 550_000L,
            currentBootCount = 3,
        )
        assertEquals(TimerStatus.RUNNING, sameBoot.status)
        assertEquals(1_000_000L, sameBoot.remainingMillis)
        assertFalse(sameBoot.usedWallClockFallback)

        val afterReboot = TimerRecoveryCalculator.reconcile(
            snapshot = snap,
            currentWallClockMillis = 1_600_000L,
            currentElapsedRealtimeMillis = 12_000L,
            currentBootCount = 4,
        )
        assertEquals(TimerStatus.AWAITING_NEXT, afterReboot.status)
        assertTrue(afterReboot.completedWhileAway)
        assertTrue(afterReboot.usedWallClockFallback)
    }

    @Test
    fun `pomodoro validation accepts custom ranges and rejects extremes`() {
        PomodoroValidation.validate(PomodoroConfig(focusMinutes = 50, shortBreakMinutes = 10, longBreakMinutes = 25))
        val err = runCatching { PomodoroValidation.validate(PomodoroConfig(focusMinutes = 0)) }.exceptionOrNull()
        assertTrue(err is DomainValidationException)
    }

    @Test
    fun `date utils round trip epoch days accurately`() {
        val day = DateUtils.toEpochDay(2027, 10, 15)
        assertEquals(Triple(2027, 10, 15), DateUtils.fromEpochDay(day))
        assertEquals("15/10/2027", DateUtils.formatDateBr(day))
        assertEquals("02:05", DateUtils.formatTimerMmSs(125_000L))
    }

    @Test
    fun `dns packet codec extracts query domain and builds nxdomain reply`() {
        val dns = byteArrayOf(
            0x12, 0x34, 0x01, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
            3, 'w'.code.toByte(), 'w'.code.toByte(), 'w'.code.toByte(),
            4, 't'.code.toByte(), 'e'.code.toByte(), 's'.code.toByte(), 't'.code.toByte(),
            3, 'c'.code.toByte(), 'o'.code.toByte(), 'm'.code.toByte(),
            0, 0x00, 0x01, 0x00, 0x01,
        )
        assertEquals("www.test.com", DnsPacketCodec.extractQueryDomain(dns))
        val nx = DnsPacketCodec.buildNxDomainResponse(dns)
        assertNotNull(nx)
        assertEquals(0x83.toByte(), nx!![3])
        assertEquals(dns[0], nx[0])
        assertEquals(dns[1], nx[1])
    }

    @Test
    fun `date utils parse Brazilian date and time safely`() {
        val epochDay = DateUtils.parseDateBr("15/10/2027")
        assertNotNull(epochDay)
        assertEquals("15/10/2027", DateUtils.formatDateBr(epochDay!!))
        assertEquals(9 * 60 + 35, DateUtils.parseHhMm("09:35"))
        val combined = DateUtils.combineDateAndTimeMillis(epochDay, 9 * 60 + 35)
        assertEquals("15/10/2027", DateUtils.formatMillisToDateBr(combined))
        assertEquals("09:35", DateUtils.formatMillisToHhMm(combined))
    }
}
