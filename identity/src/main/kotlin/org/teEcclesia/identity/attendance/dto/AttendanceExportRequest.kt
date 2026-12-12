package org.teEcclesia.identity.attendance.dto

import org.teEcclesia.identity.attendance.enums.AttendanceExportAudience
import org.teEcclesia.identity.attendance.enums.AttendanceExportScope
import org.teEcclesia.identity.entity.enums.UserRole
import java.time.LocalDate

data class AttendanceExportRequest(
    val scope: AttendanceExportScope,
    val serviceId: Long?,
    val eventIds: List<Long>?,
    val fromDate: LocalDate?,
    val toDate: LocalDate?,
    val audience: AttendanceExportAudience,
    val roles: List<UserRole>?,
    val educationalStageIds: List<Long>?,
    val educationalYearIds: List<Long>?
)
