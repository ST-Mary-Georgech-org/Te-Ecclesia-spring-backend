package org.teEcclesia.identity.attendance.service

import org.teEcclesia.identity.attendance.dto.AttendanceExportRequest
import org.teEcclesia.identity.attendance.repository.projection.AttendanceExportEventProjection

data class PreparedAttendanceExport(
    val events: List<AttendanceExportEventProjection>,
    val request: AttendanceExportRequest
)
