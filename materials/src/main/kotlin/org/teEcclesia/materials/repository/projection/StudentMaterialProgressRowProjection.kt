package org.teEcclesia.materials.repository.projection

import java.time.Instant

interface StudentMaterialProgressRowProjection {
    fun getMaterialId(): Long
    fun getTopicId(): Long?
    fun getTopicName(): String?
    fun getStudiedAt(): Instant?
}
