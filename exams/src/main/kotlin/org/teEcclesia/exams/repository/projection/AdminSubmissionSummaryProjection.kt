package org.teEcclesia.exams.repository.projection

import org.teEcclesia.exams.entity.enums.AppFlavor
import org.teEcclesia.exams.entity.enums.ExamSubmissionReason
import org.teEcclesia.exams.entity.enums.SubmissionGradingStatus
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

interface AdminSubmissionSummaryProjection {
    fun getAttemptId(): UUID
    fun getStudentId(): UUID
    fun getStudentName(): String
    fun getStudentImageUrl(): String?
    fun getSubmittedAt(): Instant
    fun getGradingStatus(): SubmissionGradingStatus
    fun getAutoGradedScore(): BigDecimal
    fun getManualGradedScore(): BigDecimal?
    fun getTotalScore(): BigDecimal?
    fun getMaxPossibleScore(): BigDecimal
    fun getAppFlavor(): AppFlavor
    fun getSubmissionReason(): ExamSubmissionReason
    fun getResourceLinkOpenedAt(): Instant?
    fun getResourceLinkCopiedAt(): Instant?
}
