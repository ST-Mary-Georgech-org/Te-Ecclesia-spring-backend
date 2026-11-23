package org.teEcclesia.exams.engine

import org.teEcclesia.exams.entity.QuestionBank
import java.math.BigDecimal

data class SampledAttemptQuestion(
    val question: QuestionBank,
    val questionOrder: Int,
    val basePointsSnapshot: BigDecimal,
    val scaledPoints: BigDecimal,
    val optionsSeed: Long,
    val isPinned: Boolean
)
