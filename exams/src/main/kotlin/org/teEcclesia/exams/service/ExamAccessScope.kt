package org.teEcclesia.exams.service

import java.util.UUID

data class ExamAccessScope(
    val callerId: UUID,
    val isFullAccess: Boolean,
    val allowedLevelIds: Set<Long>
)
