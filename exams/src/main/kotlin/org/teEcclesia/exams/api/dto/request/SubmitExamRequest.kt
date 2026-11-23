package org.teEcclesia.exams.api.dto.request

import jakarta.validation.Valid
import jakarta.validation.constraints.NotEmpty

data class SubmitExamRequest(
    @field:Valid
    @field:NotEmpty
    val answers: List<SubmitAnswerRequest>
)

