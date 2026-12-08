package org.teEcclesia.exams.api.dto.response

import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType

data class AdminBlueprintRuleResponse(
    val id: Long,
    val topicId: Long?,
    val topicName: String?,
    val lessons: List<QuestionTopicLessonResponse>,
    val questionType: QuestionType?,
    val difficulty: QuestionDifficulty?,
    val questionCount: Int,
    val displayOrder: Int
)
