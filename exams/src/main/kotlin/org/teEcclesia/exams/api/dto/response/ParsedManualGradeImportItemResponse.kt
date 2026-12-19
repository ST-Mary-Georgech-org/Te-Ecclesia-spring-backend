package org.teEcclesia.exams.api.dto.response

import java.math.BigDecimal

data class ParsedManualGradeImportItemResponse(
    val rowNumber: Int,
    val answerId: Long?,
    val studentCode: String?,
    val studentName: String?,
    val questionOrder: Int?,
    val questionText: String?,
    val answerPreview: String?,
    val maxPoints: BigDecimal?,
    val currentEarnedPoints: BigDecimal?,
    val newEarnedPoints: BigDecimal?,
    val currentFeedback: String?,
    val newFeedback: String?,
    val valid: Boolean,
    val errors: List<String>,
    val warnings: List<String>
)
