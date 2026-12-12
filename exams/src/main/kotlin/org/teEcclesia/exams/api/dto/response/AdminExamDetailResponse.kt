package org.teEcclesia.exams.api.dto.response

import org.teEcclesia.exams.entity.enums.AdminExamStatus
import org.teEcclesia.exams.entity.enums.ExamType
import org.teEcclesia.exams.entity.enums.ResultVisibilityMode
import java.math.BigDecimal
import java.time.Instant

data class AdminExamDetailResponse(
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
    val resultVisibilityMode: ResultVisibilityMode,
    val showCorrectAnswers: Boolean,
    val blueprintRules: List<AdminBlueprintRuleResponse>,
    val pinnedQuestions: List<AdminPinnedQuestionResponse>,
    val blockedUsers: List<AdminBlockedUserResponse>,
    val minAttendancePercentage: Int?,
    val attendanceEvents: List<AdminExamAttendanceEventResponse>
)
