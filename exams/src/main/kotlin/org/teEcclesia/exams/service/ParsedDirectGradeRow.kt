package org.teEcclesia.exams.service

internal data class ParsedDirectGradeRow(
    val rowNumber: Int,
    val studentCode: String,
    val rawScore: String,
    val rawAbsent: String,
    val rawNotes: String
)
