package org.teEcclesia.exams.api.dto.response

import java.math.BigDecimal

data class AdminGradingLogItemResponse(
    val id: Long,
    val answerId: Long,
    val questionOrder: Int,
    val previousPoints: BigDecimal?,
    val newPoints: BigDecimal?,
    val previousFeedback: String?,
    val newFeedback: String?
)
