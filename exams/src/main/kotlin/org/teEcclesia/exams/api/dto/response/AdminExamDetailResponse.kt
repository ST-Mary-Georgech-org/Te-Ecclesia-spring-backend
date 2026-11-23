package org.teEcclesia.exams.api.dto.response

import org.teEcclesia.exams.entity.enums.AdminExamStatus
import java.time.Instant

data class AdminExamDetailResponse(
    val id: Long,
    val title: String,
    val description: String?,
    val levelId: Long,
    val targetYearIds: List<Long>,
    val startAt: Instant,
    val endAt: Instant,
    val status: AdminExamStatus,
    val questions: List<ExamQuestionResponse>
)

