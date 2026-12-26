package com.example.domain

import java.util.Calendar
import java.util.TimeZone

/**
 * Pure Kotlin Gregorian calendar helpers safe on API 24-37 without java.time desugaring.
 * Uses Howard Hinnant's civil/days algorithms.
 */
object DateUtils {
    const val MILLIS_PER_DAY = 86_400_000L

    fun todayEpochDay(nowMillis: Long = System.currentTimeMillis(), timeZone: TimeZone = TimeZone.getDefault()): Long {
        val cal = Calendar.getInstance(timeZone)
        cal.timeInMillis = nowMillis
        return toEpochDay(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH),
        )
    }

    fun currentDayOfWeekIso(nowMillis: Long = System.currentTimeMillis(), timeZone: TimeZone = TimeZone.getDefault()): Int {
        val cal = Calendar.getInstance(timeZone)
        cal.timeInMillis = nowMillis
        return when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 1
            Calendar.TUESDAY -> 2
            Calendar.WEDNESDAY -> 3
            Calendar.THURSDAY -> 4
            Calendar.FRIDAY -> 5
            Calendar.SATURDAY -> 6
            Calendar.SUNDAY -> 7
            else -> 1
        }
    }

    fun toEpochDay(year: Int, month: Int, day: Int): Long {
        val y = year.toLong() - if (month <= 2) 1L else 0L
        val era = (if (y >= 0) y else y - 399) / 400
        val yoe = y - era * 400
        val m = month.toLong()
        val doy = (153 * (m + if (m > 2) -3 else 9) + 2) / 5 + day - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146097 + doe - 719468
    }

    fun fromEpochDay(epochDay: Long): Triple<Int, Int, Int> {
        val z = epochDay + 719468
        val era = (if (z >= 0) z else z - 146096) / 146097
        val doe = z - era * 146097
        val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
        val y = yoe + era * 400
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val d = (doy - (153 * mp + 2) / 5 + 1).toInt()
        val m = (mp + if (mp < 10) 3 else -9).toInt()
        val year = (y + if (m <= 2) 1 else 0).toInt()
        return Triple(year, m, d)
    }

    fun startOfDayMillis(epochDay: Long, timeZone: TimeZone = TimeZone.getDefault()): Long {
        val (y, m, d) = fromEpochDay(epochDay)
        val cal = Calendar.getInstance(timeZone)
        cal.set(y, m - 1, d, 0, 0, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun endOfDayMillis(epochDay: Long, timeZone: TimeZone = TimeZone.getDefault()): Long {
        return startOfDayMillis(epochDay + 1, timeZone) - 1L
    }

    fun formatDateBr(epochDay: Long): String {
        val (y, m, d) = fromEpochDay(epochDay)
        return "%02d/%02d/%04d".format(d, m, y)
    }

    fun formatDateShortBr(epochDay: Long): String {
        val (_, m, d) = fromEpochDay(epochDay)
        return "%02d/%02d".format(d, m)
    }

    fun formatDateTimeBr(millis: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        val cal = Calendar.getInstance(timeZone)
        cal.timeInMillis = millis
        val d = cal.get(Calendar.DAY_OF_MONTH)
        val m = cal.get(Calendar.MONTH) + 1
        val h = cal.get(Calendar.HOUR_OF_DAY)
        val min = cal.get(Calendar.MINUTE)
        return "%02d/%02d · %02d:%02d".format(d, m, h, min)
    }

    fun formatTimeOfDay(minutesSinceMidnight: Int): String {
        val clamped = minutesSinceMidnight.coerceIn(0, 1439)
        return "%02d:%02d".format(clamped / 60, clamped % 60)
    }

    fun formatTimerMmSs(remainingMillis: Long): String {
        val totalSeconds = ((remainingMillis + 999L) / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            "%02d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%02d:%02d".format(minutes, seconds)
        }
    }

    fun formatDurationHuman(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        val hours = safe / 3600
        val minutes = (safe % 3600) / 60
        return when {
            hours > 0 && minutes > 0 -> "${hours}h ${minutes}m"
            hours > 0 -> "${hours}h"
            minutes > 0 -> "${minutes} min"
            safe > 0 -> "${safe}s"
            else -> "0 min"
        }
    }

    fun parseDateBr(raw: String): Long? {
        val cleaned = raw.trim()
        val parts = cleaned.split("/")
        if (parts.size != 3) return null
        val d = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        val y = parts[2].toIntOrNull() ?: return null
        if (y !in 1970..2100 || m !in 1..12 || d !in 1..31) return null
        val epochDay = toEpochDay(y, m, d)
        val (ry, rm, rd) = fromEpochDay(epochDay)
        return if (ry == y && rm == m && rd == d) epochDay else null
    }

    fun parseHhMm(raw: String): Int? {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return null
        val parts = cleaned.split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val min = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || min !in 0..59) return null
        return h * 60 + min
    }

    fun formatMillisToDateBr(millis: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        return formatDateBr(todayEpochDay(millis, timeZone))
    }

    fun formatMillisToHhMm(millis: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        val cal = Calendar.getInstance(timeZone)
        cal.timeInMillis = millis
        return "%02d:%02d".format(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
    }

    fun combineDateAndTimeMillis(
        epochDay: Long,
        minutesSinceMidnight: Int,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): Long {
        val (y, m, d) = fromEpochDay(epochDay)
        val clamped = minutesSinceMidnight.coerceIn(0, 1439)
        val cal = Calendar.getInstance(timeZone)
        cal.set(y, m - 1, d, clamped / 60, clamped % 60, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun dayOfWeekLabel(dayOfWeek: Int): String = when (dayOfWeek) {
        1 -> "Seg"
        2 -> "Ter"
        3 -> "Qua"
        4 -> "Qui"
        5 -> "Sex"
        6 -> "Sáb"
        7 -> "Dom"
        else -> "Seg"
    }

    fun dayOfWeekFullLabel(dayOfWeek: Int): String = when (dayOfWeek) {
        1 -> "Segunda-feira"
        2 -> "Terça-feira"
        3 -> "Quarta-feira"
        4 -> "Quinta-feira"
        5 -> "Sexta-feira"
        6 -> "Sábado"
        7 -> "Domingo"
        else -> "Segunda-feira"
    }
}
