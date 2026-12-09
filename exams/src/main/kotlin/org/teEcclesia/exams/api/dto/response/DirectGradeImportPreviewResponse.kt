package org.teEcclesia.exams.api.dto.response

import java.math.BigDecimal

data class DirectGradeImportPreviewResponse(
    val examId: Long,
    val maxScore: BigDecimal,
    val totalRows: Int,
    val validCount: Int,
    val invalidCount: Int,
    val skippedEmptyRowsCount: Int,
    val items: List<ParsedDirectGradeImportItemResponse>
)
