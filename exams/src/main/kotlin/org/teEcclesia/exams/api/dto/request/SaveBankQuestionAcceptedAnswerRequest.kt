package org.teEcclesia.exams.api.dto.request

import jakarta.validation.constraints.NotBlank

data class SaveBankQuestionAcceptedAnswerRequest(
    val blankIndex: Int,

    @field:NotBlank
    val acceptedText: String
)
