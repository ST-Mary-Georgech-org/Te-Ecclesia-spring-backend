package org.teEcclesia.exams.api.dto.response

import com.fasterxml.jackson.annotation.JsonProperty
import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType
import java.math.BigDecimal

data class AdminBankQuestionDetailResponse(
    val id: Long,
    val levelId: Long,
    val topicId: Long?,
    val topicName: String?,
    val lessonId: Long?,
    val lessonNumber: Int?,
    val lessonTitle: String?,
    val questionType: QuestionType,
    val difficulty: QuestionDifficulty,
    val questionText: String,
    val basePoints: BigDecimal,
    val hint: String?,
    val imagePath: String?,
    val imageUrl: String?,
    @get:JsonProperty("isAutoGraded")
    val isAutoGraded: Boolean,
    val shuffleOptions: Boolean,
    val allowPartialCredit: Boolean,
    val correctBoolean: Boolean?,
    val caseSensitive: Boolean,
    val normalizeArabic: Boolean,
    val normalizeCopticDiacritics: Boolean,
    val allowedFileTypes: String?,
    val maxAudioDurationSeconds: Int?,
    val version: Int,
    val options: List<AdminBankQuestionOptionResponse>,
    val acceptedAnswers: List<AdminBankAcceptedAnswerResponse>
)
