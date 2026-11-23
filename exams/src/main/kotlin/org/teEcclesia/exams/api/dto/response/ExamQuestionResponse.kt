package org.teEcclesia.exams.api.dto.response

data class ExamQuestionResponse(
    val id: Long,
    val questionText: String,
    val questionOrder: Int
)

