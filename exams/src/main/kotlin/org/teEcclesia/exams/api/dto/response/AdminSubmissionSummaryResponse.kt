package org.teEcclesia.exams.api.dto.response

import org.teEcclesia.exams.entity.enums.AppFlavor
import org.teEcclesia.exams.entity.enums.ExamSubmissionReason
import org.teEcclesia.exams.entity.enums.SubmissionGradingStatus
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

data class AdminSubmissionSummaryResponse(
    val attemptId: UUID,
    val studentId: UUID,
    val studentName: String,
    val studentImageUrl: String?,
    val submittedAt: Instant,
    val gradingStatus: SubmissionGradingStatus,
    val autoGradedScore: BigDecimal,
    val manualGradedScore: BigDecimal?,
    val totalScore: BigDecimal?,
    val maxPossibleScore: BigDecimal,
    val pendingManualQuestionsCount: Int,
    val appFlavor: AppFlavor,
    val submissionReason: ExamSubmissionReason,
    val examResourceUrl: String?,
    val resourceLinkOpenedAt: Instant?,
    val resourceLinkCopiedAt: Instant?
)
