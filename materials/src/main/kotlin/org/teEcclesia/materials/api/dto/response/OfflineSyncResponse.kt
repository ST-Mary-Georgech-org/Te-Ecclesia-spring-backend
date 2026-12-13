package org.teEcclesia.materials.api.dto.response

data class OfflineSyncResponse(
    val removedMaterialIds: List<Long>,
    val removedAttachmentIds: List<Long>
)
