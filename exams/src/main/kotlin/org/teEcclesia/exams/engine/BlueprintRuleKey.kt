package org.teEcclesia.exams.engine

import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType

internal data class BlueprintRuleKey(
    val topicId: Long?,
    val lessonIds: Set<Long>,
    val questionType: QuestionType?,
    val difficulty: QuestionDifficulty?
)
