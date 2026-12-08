package org.teEcclesia.exams.repository.projection

import org.teEcclesia.exams.entity.enums.GradingActionType
import java.math.BigDecimal
import java.time.Instant

interface ExamGradingLogProjection {
    fun getId(): Long
    fun getActionType(): GradingActionType
    fun getActorName(): String?
    fun getPreviousMaxScore(): BigDecimal?
    fun getNewMaxScore(): BigDecimal?
    fun getPreviousTotalScore(): BigDecimal?
    fun getNewTotalScore(): BigDecimal?
    fun getCreatedAt(): Instant
}
