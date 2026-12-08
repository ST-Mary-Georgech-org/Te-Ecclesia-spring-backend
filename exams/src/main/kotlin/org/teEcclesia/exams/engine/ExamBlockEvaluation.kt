package org.teEcclesia.exams.engine

import org.teEcclesia.exams.entity.enums.ExamBlockReason

data class ExamBlockEvaluation(
    val blocked: Boolean,
    val reason: ExamBlockReason?,
    val requiredAttendancePercentage: Int?,
    val actualAttendancePercentage: Int?,
    val attendedEventsCount: Int?,
    val requiredEventsCount: Int?
)
