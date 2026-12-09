package org.teEcclesia.exams.api.dto.response

data class SaveDirectGradesResponse(
    val examId: Long,
    val savedCount: Int,
    val gradedCount: Int,
    val absentCount: Int
)
