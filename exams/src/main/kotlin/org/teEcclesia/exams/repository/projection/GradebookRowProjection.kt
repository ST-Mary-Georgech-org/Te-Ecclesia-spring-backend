package org.teEcclesia.exams.repository.projection

import org.teEcclesia.exams.entity.enums.AttemptEntrySource
import org.teEcclesia.exams.entity.enums.ExamAttemptStatus
import org.teEcclesia.exams.entity.enums.SubmissionGradingStatus
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

interface GradebookRowProjection {
    fun getStudentId(): UUID
    fun getStudentName(): String
    fun getStudentCode(): String?
    fun getDeaconsYearId(): Long?
    fun getDeaconsYearName(): String?
    fun getAttemptId(): UUID?
    fun getEntrySource(): AttemptEntrySource?
    fun getAttemptStatus(): ExamAttemptStatus?
    fun getGradingStatus(): SubmissionGradingStatus?
    fun getTotalScore(): BigDecimal?
    fun getMaxPossibleScore(): BigDecimal?
    fun getStartedAt(): Instant?
    fun getSubmittedAt(): Instant?
    fun getGradedAt(): Instant?
    fun getGradedByName(): String?
    fun getGraderNotes(): String?
    fun getAbsentMarkedAt(): Instant?
    fun getResourceLinkOpenedAt(): Instant?
    fun getResourceLinkCopiedAt(): Instant?
}
