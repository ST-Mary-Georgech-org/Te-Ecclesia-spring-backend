package org.teEcclesia.exams.api.dto.response

import java.time.LocalDate
import java.time.LocalTime

data class AdminExamAttendanceEventResponse(
    val id: Long,
    val serviceId: Long,
    val serviceName: String,
    val name: String?,
    val eventDate: LocalDate,
    val startTime: LocalTime,
    val endTime: LocalTime
)
