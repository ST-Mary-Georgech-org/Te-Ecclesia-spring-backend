package org.teEcclesia.exams.api.dto.request

import jakarta.validation.constraints.NotBlank

data class SubmitAnswerRequest(
    val questionId: Long,

    @field:NotBlank
    val answerText: String
)
