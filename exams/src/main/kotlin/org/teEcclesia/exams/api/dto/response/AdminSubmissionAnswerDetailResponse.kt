package org.teEcclesia.exams.api.dto.response

import com.fasterxml.jackson.annotation.JsonProperty
import org.teEcclesia.exams.entity.enums.AnswerGradingStatus
import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType
import java.math.BigDecimal

data class AdminSubmissionAnswerDetailResponse(
    val answerId: Long,
    val questionId: Long,
    val questionOrder: Int,
    val questionType: QuestionType,
    val difficulty: QuestionDifficulty,
    val questionText: String,
    val questionImageUrl: String?,
    val maxPoints: BigDecimal,
    @get:JsonProperty("isAutoGraded")
    val isAutoGraded: Boolean,
    val gradingStatus: AnswerGradingStatus,
    @get:JsonProperty("isCorrect")
    val isCorrect: Boolean?,
    val earnedPoints: BigDecimal?,
    val graderFeedback: String?,
    val studentAnswerText: String?,
    val studentSelectedBoolean: Boolean?,
    val correctBoolean: Boolean?,
    val acceptedAnswers: List<String>,
    val options: List<AdminAnswerOptionReviewResponse>,
    val blankReviews: List<AdminBlankAnswerReviewResponse>,
    val fileUrl: String?,
    val fileName: String?,
    val fileMimeType: String?,
    val fileSizeBytes: Long?,
    val audioDurationSeconds: Int?
)
