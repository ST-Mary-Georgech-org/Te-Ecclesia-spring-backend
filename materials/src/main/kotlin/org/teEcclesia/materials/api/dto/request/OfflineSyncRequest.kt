package org.teEcclesia.materials.api.dto.request

data class OfflineSyncRequest(
    val materialIds: List<Long>,
    val attachmentIds: List<Long>
)
