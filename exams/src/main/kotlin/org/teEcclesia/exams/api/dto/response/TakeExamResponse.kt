package org.teEcclesia.exams.api.dto.response

import java.time.Instant

data class TakeExamResponse(
    val id: Long,
    val title: String,
    val description: String?,
    val startAt: Instant,
    val endAt: Instant,
    val questions: List<TakeExamQuestionResponse>
)

