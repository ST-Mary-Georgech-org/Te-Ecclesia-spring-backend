package org.teEcclesia.exams.repository.projection

import java.util.UUID

interface AttemptPendingCountProjection {
    fun getAttemptId(): UUID
    fun getPendingCount(): Long
}
