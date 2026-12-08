package org.teEcclesia.exams.api.dto.request

import jakarta.validation.constraints.Min
import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType

data class CreateBlueprintRuleRequest(
    val topicId: Long?,
    val lessonIds: List<Long>,
    val questionType: QuestionType?,
    val difficulty: QuestionDifficulty?,

    @field:Min(1)
    val questionCount: Int,

    val displayOrder: Int
)
