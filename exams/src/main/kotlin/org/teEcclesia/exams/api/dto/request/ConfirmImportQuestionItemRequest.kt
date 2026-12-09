package org.teEcclesia.exams.api.dto.request

import com.fasterxml.jackson.annotation.JsonProperty
import jakarta.validation.Valid
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.NotBlank
import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType
import java.math.BigDecimal

data class ConfirmImportQuestionItemRequest(
    val topicId: Long?,
    val topicName: String?,
    val lessonId: Long?,
    val lessonNumber: Int?,
    val lessonTitle: String?,
    val questionType: QuestionType,
    val difficulty: QuestionDifficulty,

    @field:NotBlank
    val questionText: String,

    @field:DecimalMin("0.01")
    val basePoints: BigDecimal,

    val hint: String?,
    val imageUrl: String?,
    @param:JsonProperty("isAutoGraded")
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

    @field:Valid
    val options: List<SaveBankQuestionOptionRequest>,

    @field:Valid
    val acceptedAnswers: List<SaveBankQuestionAcceptedAnswerRequest>
)
