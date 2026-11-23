package org.teEcclesia.exams.api.dto.response

import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType
import java.math.BigDecimal

data class AdminPinnedQuestionResponse(
    val id: Long,
    val questionId: Long,
    val questionText: String,
    val questionType: QuestionType,
    val difficulty: QuestionDifficulty,
    val basePoints: BigDecimal,
    val displayOrder: Int
)
