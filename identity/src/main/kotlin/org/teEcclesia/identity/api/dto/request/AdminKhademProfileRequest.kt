package org.teEcclesia.identity.api.dto.request

data class AdminKhademProfileRequest(
    val canManageExams: Boolean,
    // TODO: Make canManageMaterials non-nullable once mobile versions prior to adding it are retired.
    val canManageMaterials: Boolean?,
    val canManageAllExamLevels: Boolean,
    val responsibleDeaconsSchoolLevelIds: List<Long>
)
