package org.teEcclesia.exams.repository.projection

import org.teEcclesia.exams.entity.enums.AnswerGradingStatus
import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

interface ManualGradingExportRowProjection {
    fun getAnswerId(): Long
    fun getAttemptId(): UUID
    fun getQuestionId(): Long
    fun getStudentCode(): String?
    fun getStudentName(): String
    fun getDeaconsYearName(): String?
    fun getStartedAt(): Instant
    fun getSubmittedAt(): Instant?
    fun getQuestionOrder(): Int
    fun getTopicName(): String?
    fun getLessonNumber(): Int?
    fun getLessonTitle(): String?
    fun getQuestionType(): QuestionType
    fun getDifficulty(): QuestionDifficulty
    fun getQuestionText(): String
    fun getQuestionHint(): String?
    fun getQuestionImageUrl(): String?
    fun getAnswerText(): String?
    fun getFileUrl(): String?
    fun getFileName(): String?
    fun getAudioDurationSeconds(): Int?
    fun getScaledPoints(): BigDecimal
    fun getGradingStatus(): AnswerGradingStatus
    fun getGraderFeedback(): String?
    fun getEarnedPoints(): BigDecimal?
}
