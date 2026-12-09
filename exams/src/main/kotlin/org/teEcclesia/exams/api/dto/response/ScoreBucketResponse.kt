package org.teEcclesia.exams.api.dto.response

import java.math.BigDecimal

data class ScoreBucketResponse(
    val label: String,
    val minPercentage: Int,
    val maxPercentage: Int,
    val count: Int,
    val percentage: BigDecimal
)
