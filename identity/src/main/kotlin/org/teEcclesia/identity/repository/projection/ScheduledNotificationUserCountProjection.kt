package org.teEcclesia.identity.repository.projection

interface ScheduledNotificationUserCountProjection {
    fun getId(): Long
    fun getUserCount(): Int
}
