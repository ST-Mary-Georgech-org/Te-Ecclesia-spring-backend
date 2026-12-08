package org.teEcclesia.exams.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.teEcclesia.exams.entity.enums.ExamBlockReason

class ExamBlockEvaluatorTest {

    private val evaluator = ExamBlockEvaluator()

    @Test
    fun `evaluate should return manual block when user is manually blocked`() {
        val result = evaluator.evaluate(
            manuallyBlocked = true,
            minAttendancePercentage = 75,
            requiredEventIds = listOf(1L, 2L),
            attendedEventIds = setOf(1L, 2L)
        )

        assertTrue(result.blocked)
        assertEquals(ExamBlockReason.MANUAL, result.reason)
        assertNull(result.requiredAttendancePercentage)
    }

    @Test
    fun `evaluate should block when attendance is strictly below minimum percentage`() {
        val result = evaluator.evaluate(
            manuallyBlocked = false,
            minAttendancePercentage = 67,
            requiredEventIds = listOf(1L, 2L, 3L),
            attendedEventIds = setOf(1L, 2L)
        )

        assertTrue(result.blocked)
        assertEquals(ExamBlockReason.ATTENDANCE, result.reason)
        assertEquals(67, result.requiredAttendancePercentage)
        assertEquals(67, result.actualAttendancePercentage)
        assertEquals(2, result.attendedEventsCount)
        assertEquals(3, result.requiredEventsCount)
    }

    @Test
    fun `evaluate should allow when attendance meets exact threshold`() {
        val result = evaluator.evaluate(
            manuallyBlocked = false,
            minAttendancePercentage = 50,
            requiredEventIds = listOf(1L, 2L, 3L, 4L),
            attendedEventIds = setOf(1L, 3L)
        )

        assertFalse(result.blocked)
        assertNull(result.reason)
    }

    @Test
    fun `evaluate should allow when no block rules are configured`() {
        val result = evaluator.evaluate(
            manuallyBlocked = false,
            minAttendancePercentage = null,
            requiredEventIds = emptyList(),
            attendedEventIds = emptySet()
        )

        assertFalse(result.blocked)
        assertNull(result.reason)
    }
}
