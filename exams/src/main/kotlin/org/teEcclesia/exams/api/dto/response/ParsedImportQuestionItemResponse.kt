package org.teEcclesia.exams.api.dto.response

import com.fasterxml.jackson.annotation.JsonProperty
import org.teEcclesia.exams.api.dto.request.SaveBankQuestionAcceptedAnswerRequest
import org.teEcclesia.exams.api.dto.request.SaveBankQuestionOptionRequest
import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType
import java.math.BigDecimal

data class ParsedImportQuestionItemResponse(
    val rowNumber: Int,
    val topicId: Long?,
    val topicName: String?,
    val lessonId: Long?,
    val lessonNumber: Int?,
    val lessonTitle: String?,
    @get:JsonProperty("isNewTopic")
    val isNewTopic: Boolean,
    @get:JsonProperty("isNewLesson")
    val isNewLesson: Boolean,
    val questionType: QuestionType?,
    val difficulty: QuestionDifficulty?,
    val questionText: String,
    val basePoints: BigDecimal,
    val hint: String?,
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
    val options: List<SaveBankQuestionOptionRequest>,
    val acceptedAnswers: List<SaveBankQuestionAcceptedAnswerRequest>,
    val valid: Boolean,
    val errors: List<String>,
    val warnings: List<String>
)
