package org.teEcclesia.exams.api.dto.response

import org.teEcclesia.exams.entity.enums.ExamType
import org.teEcclesia.exams.entity.enums.ResultVisibilityMode
import org.teEcclesia.exams.entity.enums.StudentResultStatus
import org.teEcclesia.exams.entity.enums.SubmissionGradingStatus
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

data class StudentExamResultDetailResponse(
    val examId: Long,
    val examTitle: String,
    val examType: ExamType,
    val attemptId: UUID?,
    val resultStatus: StudentResultStatus,
    val resultVisibilityMode: ResultVisibilityMode,
    val showCorrectAnswers: Boolean,
    val gradingStatus: SubmissionGradingStatus?,
    val earnedScore: BigDecimal?,
    val maxPossibleScore: BigDecimal?,
    val percentage: BigDecimal?,
    val passingScore: BigDecimal?,
    val passed: Boolean?,
    val graderNotes: String?,
    val submittedAt: Instant?,
    val gradedAt: Instant?,
    val resultsPublishedAt: Instant,
    val questions: List<StudentResultQuestionReviewResponse>
)
