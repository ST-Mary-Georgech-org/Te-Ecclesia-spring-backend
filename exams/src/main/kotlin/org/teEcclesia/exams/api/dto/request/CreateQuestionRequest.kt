package org.teEcclesia.exams.api.dto.request

import jakarta.validation.constraints.NotBlank

data class CreateQuestionRequest(
    @field:NotBlank
    val questionText: String,

    val questionOrder: Int
)
