package org.teEcclesia.materials.api.dto.response

import java.time.Instant
import java.util.UUID

data class MaterialStudentInsightResponse(
    val userId: UUID,
    val code: String?,
    val displayName: String,
    val fullName: String,
    val imageUrl: String?,
    val yearId: Long?,
    val yearName: String?,
    val firstOpenedAt: Instant?,
    val lastOpenedAt: Instant?,
    val openCount: Int,
    val downloadCount: Int,
    val linkClickCount: Int,
    val studied: Boolean,
    val studiedAt: Instant?,
    val bookmarked: Boolean,
    val bookmarkedAt: Instant?
)
