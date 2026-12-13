package org.teEcclesia.materials.repository.projection

import org.teEcclesia.materials.entity.enums.MaterialAttachmentType
import java.time.Instant

interface LargestAttachmentProjection {
    fun getAttachmentId(): Long
    fun getMaterialId(): Long
    fun getMaterialTitle(): String
    fun getLevelId(): Long
    fun getLevelName(): String
    fun getAttachmentTitle(): String
    fun getAttachmentType(): MaterialAttachmentType
    fun getOriginalFileName(): String?
    fun getFileSizeBytes(): Long
    fun getCreatedAt(): Instant
}
