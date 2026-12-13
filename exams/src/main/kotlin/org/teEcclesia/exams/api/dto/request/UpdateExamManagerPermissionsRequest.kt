package org.teEcclesia.exams.api.dto.request

data class UpdateExamManagerPermissionsRequest(
    val canManageExams: Boolean,
    val canManageMaterials: Boolean? = null,
    val canManageAllExamLevels: Boolean,
    val responsibleDeaconsSchoolLevelIds: List<Long>
)
