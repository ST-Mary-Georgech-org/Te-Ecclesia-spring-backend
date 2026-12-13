package org.teEcclesia.materials.service

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.teEcclesia.identity.entity.enums.UserRole
import org.teEcclesia.identity.exception.UnauthorizedException
import org.teEcclesia.identity.exception.UserNotFoundException
import org.teEcclesia.identity.repository.KhademProfileRepository
import org.teEcclesia.identity.repository.UserRepository
import org.teEcclesia.materials.exception.MaterialNotFoundException
import org.teEcclesia.materials.repository.MaterialRepository
import java.util.UUID

@Service
class MaterialAuthorizationService(
    private val userRepository: UserRepository,
    private val khademProfileRepository: KhademProfileRepository,
    private val materialRepository: MaterialRepository
) {

    @Transactional(readOnly = true)
    fun requireAnyManagementAccess(callerId: UUID): MaterialAccessScope {
        val role = userRepository.findRoleById(callerId)
            ?: throw UnauthorizedException("error.permission.materials_access_denied")

        return when (role) {
            UserRole.ADMIN -> MaterialAccessScope(
                callerId = callerId,
                isFullAccess = true,
                allowedLevelIds = emptySet()
            )
            UserRole.KHADEM -> {
                val profile = khademProfileRepository.findWithExamPermissionsByUserId(callerId)
                    ?: throw UnauthorizedException("error.permission.materials_access_denied")
                if (!profile.canManageMaterials) {
                    throw UnauthorizedException("error.permission.materials_access_denied")
                }
                if (profile.canManageAllExamLevels) {
                    MaterialAccessScope(
                        callerId = callerId,
                        isFullAccess = true,
                        allowedLevelIds = emptySet()
                    )
                } else {
                    val allowedLevelIds = profile.responsibleDeaconsSchoolLevels.map { it.id }.toSet()
                    if (allowedLevelIds.isEmpty()) {
                        throw UnauthorizedException("error.permission.materials_access_denied")
                    }
                    MaterialAccessScope(
                        callerId = callerId,
                        isFullAccess = false,
                        allowedLevelIds = allowedLevelIds
                    )
                }
            }
            else -> throw UnauthorizedException("error.permission.materials_access_denied")
        }
    }

    @Transactional(readOnly = true)
    fun requireLevelAccess(callerId: UUID, levelId: Long): MaterialAccessScope {
        val scope = requireAnyManagementAccess(callerId)
        if (!scope.isFullAccess && levelId !in scope.allowedLevelIds) {
            throw UnauthorizedException("error.permission.materials_access_denied")
        }
        return scope
    }

    @Transactional(readOnly = true)
    fun requireMaterialAccess(callerId: UUID, materialId: Long): MaterialAccessScope {
        val scope = requireAnyManagementAccess(callerId)
        val levelId = materialRepository.findLevelIdById(materialId) ?: throw MaterialNotFoundException()
        if (!scope.isFullAccess && levelId !in scope.allowedLevelIds) {
            throw UnauthorizedException("error.permission.materials_access_denied")
        }
        return scope
    }

    @Transactional(readOnly = true)
    fun resolveReadableScope(callerId: UUID, requestedLevelId: Long?): ReadableMaterialScope {
        val user = userRepository.findById(callerId).orElseThrow { UserNotFoundException() }
        return when (user.role) {
            UserRole.ADMIN -> {
                val levelIds = if (requestedLevelId != null) {
                    setOf(requestedLevelId)
                } else {
                    materialRepository.findAllDeaconsSchoolLevelIds().toSet()
                }
                ReadableMaterialScope(levelIds = levelIds, yearId = null)
            }
            UserRole.KHADEM -> {
                val profile = khademProfileRepository.findWithExamPermissionsByUserId(callerId)
                    ?: throw UnauthorizedException("error.permission.materials_access_denied")
                val allowedLevelIds = if (profile.canManageAllExamLevels) {
                    materialRepository.findAllDeaconsSchoolLevelIds().toSet()
                } else {
                    profile.responsibleDeaconsSchoolLevels.map { it.id }.toSet()
                }
                if (allowedLevelIds.isEmpty()) {
                    throw UnauthorizedException("error.permission.materials_access_denied")
                }
                val effectiveLevelIds = if (requestedLevelId != null) {
                    if (requestedLevelId !in allowedLevelIds) {
                        throw UnauthorizedException("error.permission.materials_access_denied")
                    }
                    setOf(requestedLevelId)
                } else {
                    allowedLevelIds
                }
                ReadableMaterialScope(levelIds = effectiveLevelIds, yearId = null)
            }
            UserRole.MAKHDOOM -> {
                val studentLevelId = user.deaconsSchoolLevel?.id
                    ?: throw UnauthorizedException("error.permission.materials_access_denied")
                if (requestedLevelId != null && requestedLevelId != studentLevelId) {
                    throw UnauthorizedException("error.permission.materials_access_denied")
                }
                ReadableMaterialScope(
                    levelIds = setOf(studentLevelId),
                    yearId = user.deaconsSchoolYear?.id
                )
            }
            else -> throw UnauthorizedException("error.permission.materials_access_denied")
        }
    }
}
