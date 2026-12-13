package org.teEcclesia.identity.api.dto.response

data class KhademProfileResponse(
    val educationalStage: LookupResponse,
    val educationalYear: LookupResponse? = null,
    val canApproveRequests: Boolean = false,
    val responsibleStages: List<LookupResponse> = emptyList(),
    val responsibleYears: List<LookupResponse> = emptyList(),
    val canManageExams: Boolean = false,
    val canManageMaterials: Boolean = false,
    val canManageAllExamLevels: Boolean = false,
    val responsibleDeaconsSchoolLevels: List<LookupResponse> = emptyList()
)