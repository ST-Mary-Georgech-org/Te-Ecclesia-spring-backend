package org.teEcclesia.materials.service

import java.util.UUID

data class MaterialAccessScope(
    val callerId: UUID,
    val isFullAccess: Boolean,
    val allowedLevelIds: Set<Long>
)
