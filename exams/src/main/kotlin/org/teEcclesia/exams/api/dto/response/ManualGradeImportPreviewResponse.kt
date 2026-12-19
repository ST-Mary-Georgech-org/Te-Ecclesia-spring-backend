package org.teEcclesia.exams.api.dto.response

data class ManualGradeImportPreviewResponse(
    val examId: Long,
    val totalRows: Int,
    val validCount: Int,
    val invalidCount: Int,
    val skippedEmptyRowsCount: Int,
    val unchangedCount: Int,
    val overwriteWarningCount: Int,
    val items: List<ParsedManualGradeImportItemResponse>
)
