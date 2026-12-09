package org.teEcclesia.exams.api.dto.response

import org.teEcclesia.exams.entity.enums.ExamType
import org.teEcclesia.exams.entity.enums.ResultVisibilityMode
import java.math.BigDecimal
import java.time.Instant

data class ExamInsightsResponse(
    val examId: Long,
    val examTitle: String,
    val examType: ExamType,
    val levelName: String,
    val totalScore: BigDecimal,
    val passingScore: BigDecimal,
    val usingDefaultPassingScore: Boolean,
    val resultsPublished: Boolean,
    val resultsPublishedAt: Instant?,
    val resultVisibilityMode: ResultVisibilityMode,
    val showCorrectAnswers: Boolean,
    val eligibleCount: Int,
    val submittedOnlineCount: Int,
    val directGradedCount: Int,
    val gradedCount: Int,
    val pendingReviewCount: Int,
    val inProgressCount: Int,
    val absentCount: Int,
    val notSubmittedCount: Int,
    val archivedCount: Int,
    val averageScore: BigDecimal?,
    val averagePercentage: BigDecimal?,
    val medianScore: BigDecimal?,
    val highestScore: BigDecimal?,
    val lowestScore: BigDecimal?,
    val passedCount: Int,
    val failedCount: Int,
    val passRatePercentage: BigDecimal?,
    val scoreDistribution: List<ScoreBucketResponse>
)
