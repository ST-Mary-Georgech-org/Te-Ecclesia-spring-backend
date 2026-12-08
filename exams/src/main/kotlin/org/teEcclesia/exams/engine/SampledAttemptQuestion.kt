package org.teEcclesia.exams.engine

import java.math.BigDecimal

data class SampledAttemptQuestion(
    val questionId: Long,
    val questionOrder: Int,
    val basePointsSnapshot: BigDecimal,
    val scaledPoints: BigDecimal,
    val optionsSeed: Long,
    val isPinned: Boolean
)
