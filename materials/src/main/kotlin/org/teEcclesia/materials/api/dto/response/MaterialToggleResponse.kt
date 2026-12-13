package org.teEcclesia.materials.api.dto.response

import java.time.Instant

data class MaterialToggleResponse(
    val materialId: Long,
    val studied: Boolean,
    val bookmarked: Boolean,
    val studiedAt: Instant?,
    val bookmarkedAt: Instant?
)
