package org.teEcclesia.exams.api.dto.response

import org.teEcclesia.exams.entity.enums.GradingActionType
import java.math.BigDecimal
import java.time.Instant

data class AdminGradingLogResponse(
    val id: Long,
    val actionType: GradingActionType,
    val actorName: String?,
    val previousMaxScore: BigDecimal?,
    val newMaxScore: BigDecimal?,
    val previousTotalScore: BigDecimal?,
    val newTotalScore: BigDecimal?,
    val createdAt: Instant,
    val items: List<AdminGradingLogItemResponse>
)
