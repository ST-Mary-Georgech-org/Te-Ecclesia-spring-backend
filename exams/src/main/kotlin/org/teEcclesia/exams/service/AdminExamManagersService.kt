package org.teEcclesia.exams.service

import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.teEcclesia.exams.api.dto.request.UpdateExamManagerPermissionsRequest
import org.teEcclesia.exams.api.dto.response.ExamManagerLevelSummaryResponse
import org.teEcclesia.exams.api.dto.response.ExamManagerResponse
import org.teEcclesia.exams.api.dto.response.toExamManagerResponse
import org.teEcclesia.exams.repository.KhademExamManagerRepository
import org.teEcclesia.identity.entity.enums.UserRole
import org.teEcclesia.identity.entity.enums.UserStatus
import org.teEcclesia.identity.exception.ResourceNotFoundException
import org.teEcclesia.identity.exception.UserNotFoundException
import org.teEcclesia.identity.repository.DeaconsSchoolLevelRepository
import org.teEcclesia.identity.repository.KhademProfileRepository
import java.util.UUID

@Service
class AdminExamManagersService(
    private val khademExamManagerRepository: KhademExamManagerRepository,
    private val khademProfileRepository: KhademProfileRepository,
    private val deaconsSchoolLevelRepository: DeaconsSchoolLevelRepository
) {

    @Transactional(readOnly = true)
    fun getExamManagers(
        search: String?,
        includeAllServants: Boolean,
        pageable: Pageable
    ): Page<ExamManagerResponse> {
        val searchPattern = search?.trim()?.takeIf { it.isNotEmpty() }?.lowercase()?.let { "%$it%" }
        val page = khademExamManagerRepository.findExamManagersPage(
            status = UserStatus.APPROVED,
            role = UserRole.KHADEM,
            includeAllServants = includeAllServants,
            searchPattern = searchPattern,
            pageable = pageable
        )
        val profileIds = page.content.map { it.getProfileId() }
        val levelsByProfileId = if (profileIds.isEmpty()) {
            emptyMap()
        } else {
            khademExamManagerRepository.findResponsibleLevelsByProfileIds(profileIds)
                .groupBy { it.getProfileId() }
        }
        return page.map { row ->
            ExamManagerResponse(
                userId = row.getUserId(),
                code = row.getCode(),
                displayName = row.getDisplayName(),
                fullName = "${row.getFirstName()} ${row.getSecondName()} ${row.getThirdName()} ${row.getLastName()}",
                phone = row.getPhone(),
                email = row.getEmail(),
                imageUrl = row.getImageUrl(),
                canManageExams = row.getCanManageExams(),
                canManageMaterials = row.getCanManageMaterials(),
                canManageAllExamLevels = row.getCanManageAllExamLevels(),
                responsibleDeaconsSchoolLevels = levelsByProfileId[row.getProfileId()].orEmpty()
                    .map { ExamManagerLevelSummaryResponse(id = it.getLevelId(), name = it.getLevelName()) }
            )
        }
    }

    @Transactional(readOnly = true)
    fun getExamManager(userId: UUID): ExamManagerResponse {
        val profile = khademProfileRepository.findWithExamPermissionsByUserId(userId)
            ?: throw UserNotFoundException()
        return profile.toExamManagerResponse()
    }

    @Transactional
    fun updateExamManagerPermissions(
        userId: UUID,
        request: UpdateExamManagerPermissionsRequest
    ): ExamManagerResponse {
        val profile = khademProfileRepository.findWithExamPermissionsByUserId(userId)
            ?: throw UserNotFoundException()

        val distinctLevelIds = request.responsibleDeaconsSchoolLevelIds.distinct()
        val levels = if (distinctLevelIds.isEmpty()) {
            emptyList()
        } else {
            val found = deaconsSchoolLevelRepository.findAllById(distinctLevelIds)
            if (found.size != distinctLevelIds.size) {
                throw ResourceNotFoundException("error.deacons_level_not_found")
            }
            found
        }

        val targetCanManageMaterials = request.canManageMaterials ?: profile.canManageMaterials
        val updated = profile.copy(
            canManageExams = request.canManageExams,
            canManageMaterials = targetCanManageMaterials,
            canManageAllExamLevels = request.canManageAllExamLevels,
            responsibleDeaconsSchoolLevels = levels
        )
        if ((request.canManageExams || targetCanManageMaterials) && !request.canManageAllExamLevels && levels.isEmpty()) {
            throw IllegalArgumentException("error.permission.exam_levels_required")
        }
        return khademProfileRepository.save(updated).toExamManagerResponse()
    }
}
