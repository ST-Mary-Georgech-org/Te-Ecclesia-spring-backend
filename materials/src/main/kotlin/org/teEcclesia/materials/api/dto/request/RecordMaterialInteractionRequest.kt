package org.teEcclesia.materials.api.dto.request

import org.teEcclesia.materials.entity.enums.MaterialInteractionType

data class RecordMaterialInteractionRequest(
    val interactionType: MaterialInteractionType,
    val attachmentId: Long?
)
