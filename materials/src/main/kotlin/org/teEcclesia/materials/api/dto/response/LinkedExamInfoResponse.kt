package org.teEcclesia.materials.api.dto.response

import org.teEcclesia.exams.entity.enums.ExamType
import org.teEcclesia.exams.entity.enums.StudentExamStatus
import java.math.BigDecimal
import java.time.Instant

data class LinkedExamInfoResponse(
    val id: Long,
    val title: String,
    val examType: ExamType,
    val status: StudentExamStatus?,
    val hasInProgressAttempt: Boolean,
    val canViewDetailedReview: Boolean,
    val startAt: Instant?,
    val endAt: Instant?,
    val totalScore: BigDecimal?,
    val studentScore: BigDecimal?
)
