package org.teEcclesia.exams.engine

import org.springframework.stereotype.Component
import org.teEcclesia.exams.entity.enums.ExamBlockReason
import kotlin.math.roundToInt

@Component
class ExamBlockEvaluator {

    fun evaluate(
        manuallyBlocked: Boolean,
        minAttendancePercentage: Int?,
        requiredEventIds: Collection<Long>,
        attendedEventIds: Set<Long>
    ): ExamBlockEvaluation {
        if (manuallyBlocked) {
            return ExamBlockEvaluation(
                blocked = true,
                reason = ExamBlockReason.MANUAL,
                requiredAttendancePercentage = null,
                actualAttendancePercentage = null,
                attendedEventsCount = null,
                requiredEventsCount = null
            )
        }

        if (minAttendancePercentage != null && requiredEventIds.isNotEmpty()) {
            val distinctRequired = requiredEventIds.toSet()
            val totalRequired = distinctRequired.size
            val attendedCount = distinctRequired.count { it in attendedEventIds }
            val actualPercentage = ((attendedCount * 100.0) / totalRequired).roundToInt()

            if (attendedCount * 100 < minAttendancePercentage * totalRequired) {
                return ExamBlockEvaluation(
                    blocked = true,
                    reason = ExamBlockReason.ATTENDANCE,
                    requiredAttendancePercentage = minAttendancePercentage,
                    actualAttendancePercentage = actualPercentage,
                    attendedEventsCount = attendedCount,
                    requiredEventsCount = totalRequired
                )
            }
        }

        return ExamBlockEvaluation(
            blocked = false,
            reason = null,
            requiredAttendancePercentage = null,
            actualAttendancePercentage = null,
            attendedEventsCount = null,
            requiredEventsCount = null
        )
    }
}
