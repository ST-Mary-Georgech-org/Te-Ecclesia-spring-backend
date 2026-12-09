package org.teEcclesia.exams.api.dto.response

import java.math.BigDecimal
import java.util.UUID

data class ParsedDirectGradeImportItemResponse(
    val rowNumber: Int,
    val studentId: UUID?,
    val studentCode: String,
    val studentName: String?,
    val deaconsYearName: String?,
    val score: BigDecimal?,
    val absent: Boolean,
    val notes: String?,
    val existingScore: BigDecimal?,
    val existingAbsent: Boolean,
    val valid: Boolean,
    val errors: List<String>,
    val warnings: List<String>
)
