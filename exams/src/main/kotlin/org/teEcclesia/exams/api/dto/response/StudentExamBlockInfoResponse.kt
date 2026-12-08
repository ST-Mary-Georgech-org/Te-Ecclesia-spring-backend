package org.teEcclesia.exams.api.dto.response

import org.teEcclesia.exams.entity.enums.ExamBlockReason

data class StudentExamBlockInfoResponse(
    val reason: ExamBlockReason,
    val requiredAttendancePercentage: Int?,
    val actualAttendancePercentage: Int?,
    val attendedEventsCount: Int?,
    val requiredEventsCount: Int?
)
