package org.teEcclesia.exams.engine

import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType
import java.math.BigDecimal

data class QuestionPoolCandidate(
    val id: Long,
    val levelId: Long,
    val topicId: Long?,
    val lessonId: Long?,
    val questionType: QuestionType,
    val difficulty: QuestionDifficulty,
    val basePoints: BigDecimal,
    val rootQuestionId: Long?,
    val isActive: Boolean
)
