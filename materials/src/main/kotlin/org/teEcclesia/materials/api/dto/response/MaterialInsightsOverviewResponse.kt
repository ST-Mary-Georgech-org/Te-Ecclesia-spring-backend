package org.teEcclesia.materials.api.dto.response

data class MaterialInsightsOverviewResponse(
    val materialId: Long,
    val materialTitle: String,
    val eligibleStudentsCount: Long,
    val uniqueViewers: Long,
    val totalOpens: Long,
    val uniqueDownloaders: Long,
    val totalDownloads: Long,
    val totalLinkClicks: Long,
    val studiedCount: Long,
    val studiedPercent: Double,
    val attachments: List<AttachmentInsightResponse>
)
