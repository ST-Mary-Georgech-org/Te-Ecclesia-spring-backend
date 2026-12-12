package org.teEcclesia.identity.attendance.repository.projection

import java.util.UUID

interface AttendancePairProjection {
    fun getUserId(): UUID
    fun getEventId(): Long
}
