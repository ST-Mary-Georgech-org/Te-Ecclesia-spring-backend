package org.teEcclesia.exams.api.dto.request

import jakarta.validation.constraints.DecimalMin
import java.math.BigDecimal

data class UpdateAttemptMaxScoreRequest(
    @field:DecimalMin("0.01")
    val maxPossibleScore: BigDecimal
)
