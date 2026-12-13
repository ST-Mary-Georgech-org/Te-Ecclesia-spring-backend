package org.teEcclesia.materials.api.dto.response

import org.teEcclesia.materials.entity.enums.MaterialAttachmentType

data class AttachmentInsightResponse(
    val attachmentId: Long,
    val title: String,
    val attachmentType: MaterialAttachmentType,
    val uniqueViewers: Long,
    val totalOpens: Long,
    val uniqueDownloaders: Long,
    val totalDownloads: Long
)
