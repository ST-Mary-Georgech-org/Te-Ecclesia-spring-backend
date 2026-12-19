package org.teEcclesia.exams.api.dto.request

import jakarta.validation.constraints.DecimalMin
import java.math.BigDecimal

data class ManualGradeImportItemRequest(
    val answerId: Long,
    @field:DecimalMin("0.00")
    val earnedPoints: BigDecimal,
    val feedback: String?
)
