package org.teEcclesia.exams.api.dto.response

import org.teEcclesia.exams.entity.enums.AdminExamStatus
import org.teEcclesia.exams.entity.enums.ExamType
import java.math.BigDecimal
import java.time.Instant

data class AdminExamSummaryResponse(
    val id: Long,
    val title: String,
    val description: String?,
    val levelId: Long,
    val defaultTopicId: Long?,
    val defaultTopicName: String?,
    val totalScore: BigDecimal,
    val passingScore: BigDecimal?,
    val examType: ExamType,
    val shuffleQuestions: Boolean,
    val showQuestionPoints: Boolean,
    val targetYearIds: List<Long>,
    val startAt: Instant,
    val endAt: Instant,
    val durationMinutes: Int?,
    val resourceUrl: String?,
    val resourceLabel: String?,
    val status: AdminExamStatus,
    val resultsPublished: Boolean,
    val resultsPublishedAt: Instant?,
    val questionCount: Int,
    val submissionCount: Int,
    val pendingReviewCount: Int
)
