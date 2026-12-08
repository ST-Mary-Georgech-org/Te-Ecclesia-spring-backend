package org.teEcclesia.identity.api.dto.response

import org.teEcclesia.identity.attendance.dto.AttendeeUserPreviewResponse
import org.teEcclesia.identity.entity.enums.NotificationRecurrenceType
import org.teEcclesia.identity.entity.enums.UserRole
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

data class ScheduledNotificationDetailResponse(
    val id: Long,
    val name: String,
    val title: String,
    val body: String,
    val recurrenceType: NotificationRecurrenceType,
    val intervalValue: Int,
    val sendTime: LocalTime,
    val daysOfWeek: List<DayOfWeek>,
    val daysOfMonth: List<Int>,
    val startDate: LocalDate?,
    val endDate: LocalDate?,
    val active: Boolean,
    val nextRunAt: Instant?,
    val lastSentAt: Instant?,
    val targetRole: UserRole?,
    val educationalStageId: Long?,
    val educationalStageName: String?,
    val targetUsers: List<AttendeeUserPreviewResponse>,
    val dataPayload: Map<String, String>
)
