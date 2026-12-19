package org.teEcclesia.exams.service

internal data class ParsedManualGradeRow(
    val rowNumber: Int,
    val rawAnswerId: String,
    val answerId: Long?,
    val rawScore: String,
    val feedback: String?
)
