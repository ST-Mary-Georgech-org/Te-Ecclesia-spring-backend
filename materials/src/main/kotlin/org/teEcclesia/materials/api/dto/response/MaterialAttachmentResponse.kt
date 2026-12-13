package org.teEcclesia.materials.api.dto.response

import org.teEcclesia.materials.entity.enums.MaterialAttachmentType
import org.teEcclesia.materials.entity.enums.MaterialLinkProvider
import java.time.Instant

data class MaterialAttachmentResponse(
    val id: Long,
    val materialId: Long,
    val attachmentType: MaterialAttachmentType,
    val title: String,
    val displayOrder: Int,
    val fileUrl: String?,
    val externalUrl: String?,
    val linkProvider: MaterialLinkProvider?,
    val originalFileName: String?,
    val mimeType: String?,
    val fileSizeBytes: Long,
    val durationSeconds: Int?,
    val createdAt: Instant
)
