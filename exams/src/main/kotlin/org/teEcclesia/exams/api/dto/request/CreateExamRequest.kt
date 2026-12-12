package org.teEcclesia.exams.api.dto.request

import jakarta.validation.Valid
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotEmpty
import org.teEcclesia.exams.entity.enums.ExamType
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

data class CreateExamRequest(
    val levelId: Long,
    val defaultTopicId: Long?,

    @field:NotEmpty
    val targetYearIds: List<Long>,

    @field:NotBlank
    val title: String,

    val description: String?,

    @field:DecimalMin("0.01")
    val totalScore: BigDecimal,

    val shuffleQuestions: Boolean,
    val startAt: Instant,
    val endAt: Instant,

    @field:Valid
    val blueprintRules: List<CreateBlueprintRuleRequest>,

    @field:Valid
    val pinnedQuestions: List<CreatePinnedQuestionRequest>,

    val blockedUserIds: List<UUID>,
    val minAttendancePercentage: Int?,
    val attendanceEventIds: List<Long>,
    val examType: ExamType? = null,
    val passingScore: BigDecimal? = null,
    val showQuestionPoints: Boolean = false,
    val durationMinutes: Int?,
    val resourceUrl: String?,
    val resourceLabel: String?
)
