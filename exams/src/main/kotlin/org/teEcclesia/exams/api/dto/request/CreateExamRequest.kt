package org.teEcclesia.exams.api.dto.request

import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotEmpty
import java.time.Instant

data class CreateExamRequest(
    val levelId: Long,

    @field:NotEmpty
    val targetYearIds: List<Long>,

    @field:NotBlank
    val title: String,

    val description: String?,

    val startAt: Instant,

    val endAt: Instant,

    @field:Valid
    @field:NotEmpty
    val questions: List<CreateQuestionRequest>
)
