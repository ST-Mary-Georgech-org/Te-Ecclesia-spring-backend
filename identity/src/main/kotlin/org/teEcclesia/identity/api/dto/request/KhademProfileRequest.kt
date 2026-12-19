package org.teEcclesia.identity.api.dto.request

data class KhademProfileRequest(
    val educationalStageId: Long,
    val educationalYearId: Long?,
    // TODO: Make canApproveRequests, responsibleStageIds, and responsibleYearIds non-nullable once mobile versions that omit default values (<= 1.5.0) are retired.
    val canApproveRequests: Boolean?,
    val responsibleStageIds: List<Long>?,
    val responsibleYearIds: List<Long>?
)
