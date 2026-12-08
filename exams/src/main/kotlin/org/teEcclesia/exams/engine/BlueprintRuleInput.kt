package org.teEcclesia.exams.engine

import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType

data class BlueprintRuleInput(
    val topicId: Long?,
    val lessonIds: Set<Long> = emptySet(),
    val questionType: QuestionType?,
    val difficulty: QuestionDifficulty?,
    val questionCount: Int,
    val displayOrder: Int
)
