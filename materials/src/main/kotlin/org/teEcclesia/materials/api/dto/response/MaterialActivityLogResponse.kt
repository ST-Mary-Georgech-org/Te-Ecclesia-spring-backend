package org.teEcclesia.materials.api.dto.response

import org.teEcclesia.materials.entity.enums.MaterialActivityAction
import java.time.Instant
import java.util.UUID

data class MaterialActivityLogResponse(
    val id: Long,
    val materialId: Long,
    val materialTitle: String,
    val levelId: Long,
    val actorUserId: UUID,
    val actorName: String,
    val action: MaterialActivityAction,
    val details: String?,
    val createdAt: Instant
)
