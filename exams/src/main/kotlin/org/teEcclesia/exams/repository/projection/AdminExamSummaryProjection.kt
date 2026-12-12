package org.teEcclesia.exams.repository.projection

import org.teEcclesia.exams.entity.enums.ExamType
import java.math.BigDecimal
import java.time.Instant

interface AdminExamSummaryProjection {
    fun getId(): Long
    fun getTitle(): String
    fun getDescription(): String?
    fun getTotalScore(): BigDecimal
    fun getPassingScore(): BigDecimal?
    fun getExamType(): ExamType
    fun getDefaultTopicId(): Long?
    fun getDefaultTopicName(): String?
    fun getShuffleQuestions(): Boolean
    fun getShowQuestionPoints(): Boolean
    fun getStartAt(): Instant
    fun getEndAt(): Instant
    fun getDurationMinutes(): Int?
    fun getResourceUrl(): String?
    fun getResourceLabel(): String?
    fun getResultsPublishedAt(): Instant?
}
