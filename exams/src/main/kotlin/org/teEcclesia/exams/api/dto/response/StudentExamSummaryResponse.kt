package org.teEcclesia.exams.api.dto.response

import com.fasterxml.jackson.annotation.JsonProperty
import org.teEcclesia.exams.entity.enums.ExamType
import org.teEcclesia.exams.entity.enums.StudentExamStatus
import org.teEcclesia.exams.entity.enums.StudentResultStatus
import java.math.BigDecimal
import java.time.Instant

data class StudentExamSummaryResponse(
    val id: Long,
    val title: String,
    val description: String?,
    val totalScore: BigDecimal,
    val startAt: Instant,
    val endAt: Instant,
    val durationMinutes: Int?,
    val attemptEffectiveEndAt: Instant?,
    val status: StudentExamStatus,
    val questionCount: Int,
    val blockInfo: StudentExamBlockInfoResponse?,
    val examType: ExamType,
    @get:JsonProperty("resultsPublished")
    val resultsPublished: Boolean,
    val resultStatus: StudentResultStatus?,
    val earnedScore: BigDecimal?,
    val maxPossibleScore: BigDecimal?,
    val passingScore: BigDecimal?,
    val passed: Boolean?,
    val graderNotes: String?,
    val canViewDetailedReview: Boolean
)
