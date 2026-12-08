package org.teEcclesia.exams.api.dto.request

import jakarta.validation.constraints.NotBlank

data class CreateQuestionTopicRequest(
    @field:NotBlank
    val name: String
)
