package org.teEcclesia.exams.api.dto.response

import org.teEcclesia.exams.entity.enums.QuestionType
import java.math.BigDecimal

data class TakeExamQuestionResponse(
    val id: Long,
    val questionType: QuestionType,
    val questionText: String,
    val questionOrder: Int,
    val scaledPoints: BigDecimal?,
    val hint: String?,
    val imageUrl: String?,
    val options: List<TakeExamOptionResponse>,
    val matchingLeftItems: List<TakeExamOptionResponse>,
    val matchingRightItems: List<TakeExamMatchingRightItemResponse>,
    val blankCount: Int,
    val allowedFileTypes: String?,
    val maxAudioDurationSeconds: Int?
)
