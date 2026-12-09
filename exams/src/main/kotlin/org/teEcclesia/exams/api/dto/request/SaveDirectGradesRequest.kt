package org.teEcclesia.exams.api.dto.request

import jakarta.validation.Valid
import jakarta.validation.constraints.NotEmpty

data class SaveDirectGradesRequest(
    @field:NotEmpty
    @field:Valid
    val entries: List<DirectGradeEntryRequest>
)
