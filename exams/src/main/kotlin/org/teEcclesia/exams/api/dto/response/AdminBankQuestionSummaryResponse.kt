package org.teEcclesia.exams.api.dto.response

import com.fasterxml.jackson.annotation.JsonProperty
import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType
import java.math.BigDecimal
import java.time.Instant

data class AdminBankQuestionSummaryResponse(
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
    @get:JsonProperty("isAutoGraded")
    val isAutoGraded: Boolean,
    val hasImage: Boolean,
    val hasHint: Boolean,
    val version: Int,
    val createdAt: Instant
)
