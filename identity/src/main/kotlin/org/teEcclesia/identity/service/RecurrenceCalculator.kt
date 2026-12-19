package org.teEcclesia.identity.service

import org.springframework.stereotype.Component
import org.teEcclesia.identity.entity.enums.NotificationRecurrenceType
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

@Component
class RecurrenceCalculator {

    private val cairoZone: ZoneId = ZoneId.of("Africa/Cairo")

    fun computeNextRunAt(
        recurrenceType: NotificationRecurrenceType,
        intervalValue: Int,
        sendTime: LocalTime,
        daysOfWeek: Set<DayOfWeek>,
        daysOfMonth: Set<Int>,
        startDate: LocalDate?,
        endDate: LocalDate?,
        afterInstant: Instant,
        previousRunAt: Instant? = null
    ): Instant? {
        val afterCairo = afterInstant.atZone(cairoZone)
        val afterDate = afterCairo.toLocalDate()

        if (endDate != null && afterDate.isAfter(endDate)) {
            return null
        }

        val candidateZdt: ZonedDateTime = when (recurrenceType) {
            NotificationRecurrenceType.HOURLY -> computeNextHourly(
                intervalHours = intervalValue.toLong(),
                sendTime = sendTime,
                startDate = startDate,
                afterCairo = afterCairo,
                previousRunAt = previousRunAt
            )
            NotificationRecurrenceType.DAILY -> computeNextDaily(
                intervalDays = intervalValue.toLong(),
                sendTime = sendTime,
                startDate = startDate,
                afterCairo = afterCairo,
                previousRunAt = previousRunAt
            )
            NotificationRecurrenceType.WEEKLY -> computeNextWeekly(
                sendTime = sendTime,
                daysOfWeek = daysOfWeek,
                startDate = startDate,
                afterCairo = afterCairo
            ) ?: return null
            NotificationRecurrenceType.MONTHLY -> computeNextMonthly(
                sendTime = sendTime,
                daysOfMonth = daysOfMonth,
                startDate = startDate,
                afterCairo = afterCairo
            ) ?: return null
        }

        if (endDate != null && candidateZdt.toLocalDate().isAfter(endDate)) {
            return null
        }
        return candidateZdt.toInstant()
    }

    private fun computeNextHourly(
        intervalHours: Long,
        sendTime: LocalTime,
        startDate: LocalDate?,
        afterCairo: ZonedDateTime,
        previousRunAt: Instant?
    ): ZonedDateTime {
        if (startDate != null) {
            val anchor = ZonedDateTime.of(startDate, sendTime, cairoZone)
            if (anchor.isAfter(afterCairo)) {
                return anchor
            }
            return advanceHourly(anchor, intervalHours, afterCairo)
        }

        if (previousRunAt != null) {
            val anchor = previousRunAt.atZone(cairoZone)
            if (anchor.isAfter(afterCairo)) {
                return anchor
            }
            return advanceHourly(anchor, intervalHours, afterCairo)
        }

        var anchor = ZonedDateTime.of(afterCairo.toLocalDate(), sendTime, cairoZone)
        if (anchor.isAfter(afterCairo)) {
            while (anchor.minusHours(intervalHours).isAfter(afterCairo)) {
                anchor = anchor.minusHours(intervalHours)
            }
            return anchor
        }
        return advanceHourly(anchor, intervalHours, afterCairo)
    }

    private fun advanceHourly(
        anchor: ZonedDateTime,
        intervalHours: Long,
        afterCairo: ZonedDateTime
    ): ZonedDateTime {
        val hoursPassed = ChronoUnit.HOURS.between(anchor, afterCairo)
        val steps = (hoursPassed / intervalHours) + 1L
        var candidate = anchor.plusHours(steps * intervalHours)
        while (!candidate.isAfter(afterCairo)) {
            candidate = candidate.plusHours(intervalHours)
        }
        return candidate
    }

    private fun computeNextDaily(
        intervalDays: Long,
        sendTime: LocalTime,
        startDate: LocalDate?,
        afterCairo: ZonedDateTime,
        previousRunAt: Instant?
    ): ZonedDateTime {
        val anchorDate = startDate ?: previousRunAt?.atZone(cairoZone)?.toLocalDate() ?: afterCairo.toLocalDate()
        val anchor = ZonedDateTime.of(anchorDate, sendTime, cairoZone)
        if (anchor.isAfter(afterCairo)) {
            return anchor
        }
        val daysPassed = ChronoUnit.DAYS.between(anchorDate, afterCairo.toLocalDate())
        val cycles = (daysPassed / intervalDays).coerceAtLeast(0L)
        var candidateDate = anchorDate.plusDays(cycles * intervalDays)
        var candidate = ZonedDateTime.of(candidateDate, sendTime, cairoZone)
        while (!candidate.isAfter(afterCairo)) {
            candidateDate = candidateDate.plusDays(intervalDays)
            candidate = ZonedDateTime.of(candidateDate, sendTime, cairoZone)
        }
        return candidate
    }

    private fun computeNextWeekly(
        sendTime: LocalTime,
        daysOfWeek: Set<DayOfWeek>,
        startDate: LocalDate?,
        afterCairo: ZonedDateTime
    ): ZonedDateTime? {
        if (daysOfWeek.isEmpty()) return null
        val searchStart = if (startDate != null && startDate.isAfter(afterCairo.toLocalDate())) {
            startDate
        } else {
            afterCairo.toLocalDate()
        }
        for (offset in 0L..14L) {
            val date = searchStart.plusDays(offset)
            if (date.dayOfWeek in daysOfWeek) {
                val candidate = ZonedDateTime.of(date, sendTime, cairoZone)
                if (candidate.isAfter(afterCairo)) {
                    return candidate
                }
            }
        }
        return null
    }

    private fun computeNextMonthly(
        sendTime: LocalTime,
        daysOfMonth: Set<Int>,
        startDate: LocalDate?,
        afterCairo: ZonedDateTime
    ): ZonedDateTime? {
        if (daysOfMonth.isEmpty()) return null
        val searchStart = if (startDate != null && startDate.isAfter(afterCairo.toLocalDate())) {
            startDate
        } else {
            afterCairo.toLocalDate()
        }
        var currentYm = YearMonth.from(searchStart)
        repeat(24) {
            val lastDay = currentYm.lengthOfMonth()
            val candidateDays = daysOfMonth
                .map { it.coerceIn(1, lastDay) }
                .distinct()
                .sorted()
            for (day in candidateDays) {
                val date = currentYm.atDay(day)
                if (date.isBefore(searchStart)) continue
                val candidate = ZonedDateTime.of(date, sendTime, cairoZone)
                if (candidate.isAfter(afterCairo)) {
                    return candidate
                }
            }
            currentYm = currentYm.plusMonths(1)
        }
        return null
    }
}
