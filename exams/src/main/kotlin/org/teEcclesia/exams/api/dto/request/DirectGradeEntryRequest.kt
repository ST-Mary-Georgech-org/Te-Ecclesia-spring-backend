package org.teEcclesia.exams.api.dto.request

import java.math.BigDecimal
import java.util.UUID

data class DirectGradeEntryRequest(
    val studentId: UUID,
    val score: BigDecimal?,
    val absent: Boolean,
    val notes: String?
)
