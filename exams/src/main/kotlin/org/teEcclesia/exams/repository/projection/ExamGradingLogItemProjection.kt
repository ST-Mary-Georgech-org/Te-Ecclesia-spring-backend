package org.teEcclesia.exams.repository.projection

import java.math.BigDecimal

interface ExamGradingLogItemProjection {
    fun getId(): Long
    fun getLogId(): Long
    fun getAnswerId(): Long
    fun getQuestionOrder(): Int
    fun getPreviousPoints(): BigDecimal?
    fun getNewPoints(): BigDecimal?
    fun getPreviousFeedback(): String?
    fun getNewFeedback(): String?
}
