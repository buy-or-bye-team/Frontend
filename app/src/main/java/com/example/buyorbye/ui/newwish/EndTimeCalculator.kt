package com.example.buyorbye.ui.newwish

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId

enum class EndTimeQuickPick(val daysFromToday: Long) {
    Today(0),
    Tomorrow(1),
    InThreeDays(3),
    InOneWeek(7),
    InTwoWeeks(14),
}

enum class Meridiem {
    AM,
    PM,
}

internal sealed interface EndTimeConversionResult {
    data class Valid(val instant: Instant) : EndTimeConversionResult
    data object InvalidTime : EndTimeConversionResult
    data object NonexistentLocalTime : EndTimeConversionResult
}

internal object EndTimeCalculator {
    fun dateForQuickPick(today: LocalDate, quickPick: EndTimeQuickPick): LocalDate =
        today.plusDays(quickPick.daysFromToday)

    fun matchingQuickPick(today: LocalDate, selectedDate: LocalDate): EndTimeQuickPick? =
        EndTimeQuickPick.entries.firstOrNull {
            dateForQuickPick(today, it) == selectedDate
        }

    fun toLocalTime(hour: String, minute: String, meridiem: Meridiem): LocalTime? {
        val hour12 = hour.toIntOrNull() ?: return null
        val minuteValue = minute.toIntOrNull() ?: return null
        if (hour12 !in 1..12 || minuteValue !in 0..59) return null
        val hour24 = (hour12 % 12) + if (meridiem == Meridiem.PM) 12 else 0
        return LocalTime.of(hour24, minuteValue)
    }

    fun toInstant(
        date: LocalDate,
        hour: String,
        minute: String,
        meridiem: Meridiem,
        zoneId: ZoneId,
    ): EndTimeConversionResult {
        val time = toLocalTime(hour, minute, meridiem)
            ?: return EndTimeConversionResult.InvalidTime
        val localDateTime = LocalDateTime.of(date, time)
        val offsets = zoneId.rules.getValidOffsets(localDateTime)
        if (offsets.isEmpty()) return EndTimeConversionResult.NonexistentLocalTime

        // During a DST overlap, the earlier offset is selected deterministically.
        return EndTimeConversionResult.Valid(localDateTime.toInstant(offsets.first()))
    }

    fun monthCells(month: YearMonth): List<LocalDate?> {
        val firstDate = month.atDay(1)
        val leadingEmptyCells = firstDate.dayOfWeek.value % 7
        return List(42) { index ->
            val day = index - leadingEmptyCells + 1
            if (day in 1..month.lengthOfMonth()) month.atDay(day) else null
        }
    }
}
