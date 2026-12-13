package org.teEcclesia.exams.api.dto.response

import org.teEcclesia.identity.entity.KhademProfile
import java.util.UUID

data class ExamManagerResponse(
    val userId: UUID,
    val code: String?,
    val displayName: String,
    val fullName: String,
    val phone: String,
    val email: String?,
    val imageUrl: String?,
    val canManageExams: Boolean,
    val canManageMaterials: Boolean,
    val canManageAllExamLevels: Boolean,
    val responsibleDeaconsSchoolLevels: List<ExamManagerLevelSummaryResponse>
)

fun KhademProfile.toExamManagerResponse(): ExamManagerResponse {
    return ExamManagerResponse(
        userId = user.id,
        code = user.code,
        displayName = user.displayName,
        fullName = user.fullName,
        phone = user.phone,
        email = user.email,
        imageUrl = user.imageUrl,
        canManageExams = canManageExams,
        canManageMaterials = canManageMaterials,
        canManageAllExamLevels = canManageAllExamLevels,
        responsibleDeaconsSchoolLevels = responsibleDeaconsSchoolLevels
            .sortedBy { it.name }
            .map { ExamManagerLevelSummaryResponse(id = it.id, name = it.name) }
    )
}
