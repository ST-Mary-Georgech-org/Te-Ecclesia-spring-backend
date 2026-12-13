package org.teEcclesia.materials.service

data class ReadableMaterialScope(
    val levelIds: Set<Long>,
    val yearId: Long?
)
