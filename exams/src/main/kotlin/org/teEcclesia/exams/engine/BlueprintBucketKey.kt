package org.teEcclesia.exams.engine

import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType

internal data class BlueprintBucketKey(
    val topicId: Long?,
    val lessonId: Long?,
    val questionType: QuestionType,
    val difficulty: QuestionDifficulty
)
