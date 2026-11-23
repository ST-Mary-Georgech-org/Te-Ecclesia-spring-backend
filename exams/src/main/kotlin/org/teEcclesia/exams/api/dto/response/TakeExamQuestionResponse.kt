package org.teEcclesia.exams.api.dto.response

data class TakeExamQuestionResponse(
    val id: Long,
    val questionText: String,
    val questionOrder: Int
)

