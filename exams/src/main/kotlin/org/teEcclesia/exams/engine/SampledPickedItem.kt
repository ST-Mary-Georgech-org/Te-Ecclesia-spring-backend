package org.teEcclesia.exams.engine

import java.math.BigDecimal

internal data class SampledPickedItem(
    val questionId: Long,
    val basePoints: BigDecimal,
    val displayOrder: Int,
    val subOrder: Int,
    val isPinned: Boolean
)
