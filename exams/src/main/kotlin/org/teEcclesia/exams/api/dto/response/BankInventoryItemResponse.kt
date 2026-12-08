package org.teEcclesia.exams.api.dto.response

import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType

data class BankInventoryItemResponse(
    val topicId: Long?,
    val lessonId: Long?,
    val questionType: QuestionType,
    val difficulty: QuestionDifficulty,
    val count: Int
)
