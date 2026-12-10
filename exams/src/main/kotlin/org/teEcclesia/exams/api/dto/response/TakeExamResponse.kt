package org.teEcclesia.exams.api.dto.response

import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

data class TakeExamResponse(
    val id: Long,
    val attemptId: UUID,
    val title: String,
    val description: String?,
    val totalScore: BigDecimal,
    val showQuestionPoints: Boolean,
    val startAt: Instant,
    val endAt: Instant,
    val questions: List<TakeExamQuestionResponse>
)
