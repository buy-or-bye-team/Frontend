package com.example.buyorbye.ui.newwish

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EndTimeCalculatorTest {
    private val today = LocalDate.of(2026, 11, 8)

    @Test
    fun quickPicksUseCalendarDaysAndMatchTheSelectedDate() {
        assertEquals(today, EndTimeCalculator.dateForQuickPick(today, EndTimeQuickPick.Today))
        assertEquals(today.plusDays(1), EndTimeCalculator.dateForQuickPick(today, EndTimeQuickPick.Tomorrow))
        assertEquals(today.plusDays(3), EndTimeCalculator.dateForQuickPick(today, EndTimeQuickPick.InThreeDays))
        assertEquals(today.plusDays(7), EndTimeCalculator.dateForQuickPick(today, EndTimeQuickPick.InOneWeek))
        assertEquals(today.plusDays(14), EndTimeCalculator.dateForQuickPick(today, EndTimeQuickPick.InTwoWeeks))
        assertEquals(
            EndTimeQuickPick.InOneWeek,
            EndTimeCalculator.matchingQuickPick(today, today.plusDays(7)),
        )
        assertNull(EndTimeCalculator.matchingQuickPick(today, today.plusDays(4)))
    }

    @Test
    fun twelveAmAndPmConvertCorrectlyAndInvalidTimeIsRejected() {
        assertEquals(0, EndTimeCalculator.toLocalTime("12", "00", Meridiem.AM)?.hour)
        assertEquals(12, EndTimeCalculator.toLocalTime("12", "00", Meridiem.PM)?.hour)
        assertEquals(23, EndTimeCalculator.toLocalTime("11", "59", Meridiem.PM)?.hour)
        assertNull(EndTimeCalculator.toLocalTime("0", "30", Meridiem.AM))
        assertNull(EndTimeCalculator.toLocalTime("9", "60", Meridiem.PM))
    }

    @Test
    fun calendarHandlesLeapYearAndSundayFirstGrid() {
        val cells = EndTimeCalculator.monthCells(YearMonth.of(2028, 2))
        assertEquals(42, cells.size)
        assertEquals(LocalDate.of(2028, 2, 1), cells.first { it != null })
        assertEquals(LocalDate.of(2028, 2, 29), cells.last { it != null })
        assertEquals(LocalDate.of(2026, 11, 1), EndTimeCalculator.monthCells(YearMonth.of(2026, 11)).first())
    }

    @Test
    fun dstGapIsRejectedAndOverlapUsesEarlierOffset() {
        val newYork = ZoneId.of("America/New_York")
        assertTrue(
            EndTimeCalculator.toInstant(
                LocalDate.of(2026, 3, 8), "2", "30", Meridiem.AM, newYork,
            ) is EndTimeConversionResult.NonexistentLocalTime,
        )
        val overlap = EndTimeCalculator.toInstant(
            LocalDate.of(2026, 11, 1), "1", "30", Meridiem.AM, newYork,
        ) as EndTimeConversionResult.Valid
        assertEquals(Instant.parse("2026-11-01T05:30:00Z"), overlap.instant)
    }
}
