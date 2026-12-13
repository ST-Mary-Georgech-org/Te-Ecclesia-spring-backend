package org.teEcclesia.materials.api.dto.response

import org.teEcclesia.materials.entity.enums.MaterialAttachmentType
import java.time.Instant

data class LargestAttachmentResponse(
    val attachmentId: Long,
    val materialId: Long,
    val materialTitle: String,
    val levelId: Long,
    val levelName: String,
    val attachmentTitle: String,
    val attachmentType: MaterialAttachmentType,
    val originalFileName: String?,
    val fileSizeBytes: Long,
    val createdAt: Instant
)
