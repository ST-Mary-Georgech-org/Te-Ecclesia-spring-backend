package org.teEcclesia.exams.repository.projection

import java.math.BigDecimal
import java.time.Instant

interface AdminExamSummaryProjection {
    fun getId(): Long
    fun getTitle(): String
    fun getDescription(): String?
    fun getTotalScore(): BigDecimal
    fun getDefaultTopicId(): Long?
    fun getDefaultTopicName(): String?
    fun getShuffleQuestions(): Boolean
    fun getStartAt(): Instant
    fun getEndAt(): Instant
}
