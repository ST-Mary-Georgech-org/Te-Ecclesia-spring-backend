package org.teEcclesia.exams.api.dto.request

import jakarta.validation.Valid
import jakarta.validation.constraints.NotEmpty

data class ConfirmQuestionImportRequest(
    @field:NotEmpty
    @field:Valid
    val items: List<ConfirmImportQuestionItemRequest>
)
