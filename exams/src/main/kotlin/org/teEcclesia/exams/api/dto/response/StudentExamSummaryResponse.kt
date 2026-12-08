package org.teEcclesia.exams.api.dto.response

import org.teEcclesia.exams.entity.enums.StudentExamStatus
import java.math.BigDecimal
import java.time.Instant

data class StudentExamSummaryResponse(
    val id: Long,
    val title: String,
    val description: String?,
    val totalScore: BigDecimal,
    val startAt: Instant,
    val endAt: Instant,
    val status: StudentExamStatus,
    val questionCount: Int,
    val blockInfo: StudentExamBlockInfoResponse?
)
