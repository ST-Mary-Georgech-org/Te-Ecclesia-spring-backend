package org.teEcclesia.materials.api.dto.response

import org.springframework.data.domain.Page

data class StorageUsageResponse(
    val usedBytes: Long,
    val maxBytes: Long,
    val usagePercent: Double,
    val warningThresholdPercent: Int,
    val warningReached: Boolean,
    val quotaExceeded: Boolean,
    val largestAttachments: Page<LargestAttachmentResponse>
)
