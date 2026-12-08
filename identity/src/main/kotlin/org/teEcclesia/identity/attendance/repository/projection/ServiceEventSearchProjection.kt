package org.teEcclesia.identity.attendance.repository.projection

import java.time.LocalDate
import java.time.LocalTime

interface ServiceEventSearchProjection {
    fun getId(): Long
    fun getServiceId(): Long
    fun getServiceName(): String
    fun getName(): String?
    fun getEventDate(): LocalDate
    fun getStartTime(): LocalTime
    fun getEndTime(): LocalTime
    fun getAttendeeCount(): Long
}
