package org.teEcclesia.identity.service

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.teEcclesia.identity.entity.enums.NotificationRecurrenceType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class RecurrenceCalculatorTest {

    private val calculator = RecurrenceCalculator()
    private val cairoZone = ZoneId.of("Africa/Cairo")

    @Test
    fun `computeNextRunAt should advance hourly schedule skipping missed runs`() {
        val after = ZonedDateTime.of(2026, 12, 10, 14, 30, 0, 0, cairoZone).toInstant()

        val next = calculator.computeNextRunAt(
            recurrenceType = NotificationRecurrenceType.HOURLY,
            intervalValue = 3,
            sendTime = LocalTime.of(9, 0),
            daysOfWeek = emptySet(),
            daysOfMonth = emptySet(),
            startDate = LocalDate.of(2026, 12, 10),
            endDate = null,
            afterInstant = after
        )

        val expected = ZonedDateTime.of(2026, 12, 10, 15, 0, 0, 0, cairoZone).toInstant()
        assertEquals(expected, next)
    }

    @Test
    fun `computeNextRunAt should not skip overnight hourly slots when startDate is null`() {
        val after = ZonedDateTime.of(2026, 12, 20, 0, 0, 5, 0, cairoZone).toInstant()

        val next = calculator.computeNextRunAt(
            recurrenceType = NotificationRecurrenceType.HOURLY,
            intervalValue = 6,
            sendTime = LocalTime.of(18, 0),
            daysOfWeek = emptySet(),
            daysOfMonth = emptySet(),
            startDate = null,
            endDate = null,
            afterInstant = after
        )

        val expected = ZonedDateTime.of(2026, 12, 20, 6, 0, 0, 0, cairoZone).toInstant()
        assertEquals(expected, next)
    }

    @Test
    fun `computeNextRunAt should advance hourly schedule from previousRunAt across midnight without drift`() {
        val previousRun = ZonedDateTime.of(2026, 12, 19, 23, 0, 0, 0, cairoZone).toInstant()
        val after = ZonedDateTime.of(2026, 12, 19, 23, 0, 3, 0, cairoZone).toInstant()

        val next = calculator.computeNextRunAt(
            recurrenceType = NotificationRecurrenceType.HOURLY,
            intervalValue = 5,
            sendTime = LocalTime.of(18, 0),
            daysOfWeek = emptySet(),
            daysOfMonth = emptySet(),
            startDate = null,
            endDate = null,
            afterInstant = after,
            previousRunAt = previousRun
        )

        val expected = ZonedDateTime.of(2026, 12, 20, 4, 0, 0, 0, cairoZone).toInstant()
        assertEquals(expected, next)
    }

    @Test
    fun `computeNextRunAt should respect future startDate for hourly schedule`() {
        val after = ZonedDateTime.of(2026, 12, 20, 0, 0, 5, 0, cairoZone).toInstant()

        val next = calculator.computeNextRunAt(
            recurrenceType = NotificationRecurrenceType.HOURLY,
            intervalValue = 6,
            sendTime = LocalTime.of(18, 0),
            daysOfWeek = emptySet(),
            daysOfMonth = emptySet(),
            startDate = LocalDate.of(2026, 12, 20),
            endDate = null,
            afterInstant = after
        )

        val expected = ZonedDateTime.of(2026, 12, 20, 18, 0, 0, 0, cairoZone).toInstant()
        assertEquals(expected, next)
    }

    @Test
    fun `computeNextRunAt should compute next daily run respecting interval`() {
        val after = ZonedDateTime.of(2026, 12, 10, 10, 0, 0, 0, cairoZone).toInstant()

        val next = calculator.computeNextRunAt(
            recurrenceType = NotificationRecurrenceType.DAILY,
            intervalValue = 2,
            sendTime = LocalTime.of(9, 0),
            daysOfWeek = emptySet(),
            daysOfMonth = emptySet(),
            startDate = LocalDate.of(2026, 12, 10),
            endDate = null,
            afterInstant = after
        )

        val expected = ZonedDateTime.of(2026, 12, 12, 9, 0, 0, 0, cairoZone).toInstant()
        assertEquals(expected, next)
    }

    @Test
    fun `computeNextRunAt should find next matching weekday`() {
        val after = ZonedDateTime.of(2026, 12, 8, 12, 0, 0, 0, cairoZone).toInstant()

        val next = calculator.computeNextRunAt(
            recurrenceType = NotificationRecurrenceType.WEEKLY,
            intervalValue = 1,
            sendTime = LocalTime.of(18, 30),
            daysOfWeek = setOf(DayOfWeek.THURSDAY, DayOfWeek.SUNDAY),
            daysOfMonth = emptySet(),
            startDate = null,
            endDate = null,
            afterInstant = after
        )

        val expected = ZonedDateTime.of(2026, 12, 10, 18, 30, 0, 0, cairoZone).toInstant()
        assertEquals(expected, next)
    }

    @Test
    fun `computeNextRunAt should clamp day 31 to last day of February`() {
        val after = ZonedDateTime.of(2027, 2, 1, 10, 0, 0, 0, cairoZone).toInstant()

        val next = calculator.computeNextRunAt(
            recurrenceType = NotificationRecurrenceType.MONTHLY,
            intervalValue = 1,
            sendTime = LocalTime.of(8, 0),
            daysOfWeek = emptySet(),
            daysOfMonth = setOf(31),
            startDate = null,
            endDate = null,
            afterInstant = after
        )

        val expected = ZonedDateTime.of(2027, 2, 28, 8, 0, 0, 0, cairoZone).toInstant()
        assertEquals(expected, next)
    }

    @Test
    fun `computeNextRunAt should return null when next run exceeds endDate`() {
        val after = ZonedDateTime.of(2026, 12, 10, 20, 0, 0, 0, cairoZone).toInstant()

        val next = calculator.computeNextRunAt(
            recurrenceType = NotificationRecurrenceType.DAILY,
            intervalValue = 1,
            sendTime = LocalTime.of(9, 0),
            daysOfWeek = emptySet(),
            daysOfMonth = emptySet(),
            startDate = LocalDate.of(2026, 12, 1),
            endDate = LocalDate.of(2026, 12, 10),
            afterInstant = after
        )

        assertNull(next)
    }
}
