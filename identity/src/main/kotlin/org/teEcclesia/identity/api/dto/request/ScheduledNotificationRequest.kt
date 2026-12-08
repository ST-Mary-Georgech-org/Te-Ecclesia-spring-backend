package org.teEcclesia.identity.api.dto.request

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import org.teEcclesia.identity.entity.enums.NotificationRecurrenceType
import org.teEcclesia.identity.entity.enums.UserRole
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

data class ScheduledNotificationRequest(
    @field:NotBlank
    @field:Size(max = 150)
    val name: String,

    @field:NotBlank
    @field:Size(max = 255)
    val title: String,

    @field:NotBlank
    @field:Size(max = 1000)
    val body: String,

    val userIds: List<UUID>?,
    val role: UserRole?,
    val educationalStageId: Long?,
    val dataPayload: Map<String, String>?,

    val recurrenceType: NotificationRecurrenceType,
    val intervalValue: Int,
    val sendTime: LocalTime,
    val daysOfWeek: List<DayOfWeek>,
    val daysOfMonth: List<Int>,
    val startDate: LocalDate?,
    val endDate: LocalDate?,
    val active: Boolean
)
