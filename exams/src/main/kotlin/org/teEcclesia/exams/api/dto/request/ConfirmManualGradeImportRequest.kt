package org.teEcclesia.exams.api.dto.request

import jakarta.validation.Valid
import jakarta.validation.constraints.NotEmpty

data class ConfirmManualGradeImportRequest(
    @field:NotEmpty
    @field:Valid
    val grades: List<ManualGradeImportItemRequest>
)
