package org.teEcclesia.exams.api.dto.response

import org.springframework.data.domain.Page
import java.math.BigDecimal

data class AdminExamSubmissionsResponse(
    val examId: Long,
    val examTitle: String,
    val totalScore: BigDecimal,
    val totalSubmissions: Long,
    val pendingReviewCount: Long,
    val gradedCount: Long,
    val archivedCount: Long,
    val submissions: Page<AdminSubmissionSummaryResponse>
)
