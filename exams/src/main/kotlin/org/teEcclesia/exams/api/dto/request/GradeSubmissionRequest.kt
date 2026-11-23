package org.teEcclesia.exams.api.dto.request

import jakarta.validation.Valid
import jakarta.validation.constraints.NotEmpty

data class GradeSubmissionRequest(
    @field:Valid
    @field:NotEmpty
    val grades: List<GradeAnswerRequest>
)
