package org.teEcclesia.exams.api.dto.response

import org.teEcclesia.exams.entity.enums.StudentExamStatus
import java.time.Instant

data class StudentExamSummaryResponse(
    val id: Long,
    val title: String,
    val description: String?,
    val startAt: Instant,
    val endAt: Instant,
    val status: StudentExamStatus,
    val questionCount: Int
)

