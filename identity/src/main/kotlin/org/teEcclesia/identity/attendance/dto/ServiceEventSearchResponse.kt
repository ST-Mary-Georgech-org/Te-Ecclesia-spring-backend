package org.teEcclesia.identity.attendance.dto

import java.time.LocalDate
import java.time.LocalTime

data class ServiceEventSearchResponse(
    val id: Long,
    val serviceId: Long,
    val serviceName: String,
    val name: String?,
    val eventDate: LocalDate,
    val startTime: LocalTime,
    val endTime: LocalTime,
    val attendeeCount: Long
)
