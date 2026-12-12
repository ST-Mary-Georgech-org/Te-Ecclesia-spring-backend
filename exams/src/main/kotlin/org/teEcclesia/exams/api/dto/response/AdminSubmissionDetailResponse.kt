package org.teEcclesia.exams.api.dto.response

import com.fasterxml.jackson.annotation.JsonProperty
import org.teEcclesia.exams.entity.enums.AppFlavor
import org.teEcclesia.exams.entity.enums.ExamSubmissionReason
import org.teEcclesia.exams.entity.enums.SubmissionGradingStatus
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

data class AdminSubmissionDetailResponse(
    val attemptId: UUID,
    val examId: Long,
    val examTitle: String,
    val studentId: UUID,
    val studentName: String,
    val studentImageUrl: String?,
    val appFlavor: AppFlavor,
    val submissionReason: ExamSubmissionReason,
    val submittedAt: Instant,
    val gradingStatus: SubmissionGradingStatus,
    val autoGradedScore: BigDecimal,
    val manualGradedScore: BigDecimal?,
    val totalScore: BigDecimal?,
    val maxPossibleScore: BigDecimal,
    val gradedByName: String?,
    val gradedAt: Instant?,
    @get:JsonProperty("isArchived")
    val isArchived: Boolean,
    val archivedAt: Instant?,
    val archivedByName: String?,
    val examResourceUrl: String?,
    val resourceLinkOpenedAt: Instant?,
    val resourceLinkCopiedAt: Instant?,
    val answers: List<AdminSubmissionAnswerDetailResponse>
)
