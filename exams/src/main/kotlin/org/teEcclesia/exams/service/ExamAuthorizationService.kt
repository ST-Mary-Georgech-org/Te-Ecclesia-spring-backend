package org.teEcclesia.exams.service

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.teEcclesia.exams.exception.BankQuestionNotFoundException
import org.teEcclesia.exams.exception.ExamNotFoundException
import org.teEcclesia.exams.repository.ExamRepository
import org.teEcclesia.exams.repository.QuestionBankRepository
import org.teEcclesia.identity.entity.enums.UserRole
import org.teEcclesia.identity.exception.UnauthorizedException
import org.teEcclesia.identity.repository.KhademProfileRepository
import org.teEcclesia.identity.repository.UserRepository
import java.util.UUID

@Service
class ExamAuthorizationService(
    private val userRepository: UserRepository,
    private val khademProfileRepository: KhademProfileRepository,
    private val examRepository: ExamRepository,
    private val questionBankRepository: QuestionBankRepository
) {

    @Transactional(readOnly = true)
    fun requireAnyExamManagementAccess(callerId: UUID): ExamAccessScope {
        return resolveManagementScope(callerId = callerId, allowMaterialsOnly = false)
    }

    @Transactional(readOnly = true)
    fun requireAnyStudyManagementAccess(callerId: UUID): ExamAccessScope {
        return resolveManagementScope(callerId = callerId, allowMaterialsOnly = true)
    }

    private fun resolveManagementScope(callerId: UUID, allowMaterialsOnly: Boolean): ExamAccessScope {
        val role = userRepository.findRoleById(callerId)
            ?: throw UnauthorizedException("error.permission.exams_access_denied")

        return when (role) {
            UserRole.ADMIN -> ExamAccessScope(
                callerId = callerId,
                isFullAccess = true,
                allowedLevelIds = emptySet()
            )
            UserRole.KHADEM -> {
                val profile = khademProfileRepository.findWithExamPermissionsByUserId(callerId)
                    ?: throw UnauthorizedException("error.permission.exams_access_denied")
                val hasPermission = profile.canManageExams || (allowMaterialsOnly && profile.canManageMaterials)
                if (!hasPermission) {
                    throw UnauthorizedException("error.permission.exams_access_denied")
                }
                if (profile.canManageAllExamLevels) {
                    ExamAccessScope(
                        callerId = callerId,
                        isFullAccess = true,
                        allowedLevelIds = emptySet()
                    )
                } else {
                    val allowedLevelIds = profile.responsibleDeaconsSchoolLevels.map { it.id }.toSet()
                    if (allowedLevelIds.isEmpty()) {
                        throw UnauthorizedException("error.permission.exams_access_denied")
                    }
                    ExamAccessScope(
                        callerId = callerId,
                        isFullAccess = false,
                        allowedLevelIds = allowedLevelIds
                    )
                }
            }
            else -> throw UnauthorizedException("error.permission.exams_access_denied")
        }
    }

    @Transactional(readOnly = true)
    fun requireLevelAccess(callerId: UUID, levelId: Long): ExamAccessScope {
        val scope = requireAnyExamManagementAccess(callerId)
        if (!scope.isFullAccess && levelId !in scope.allowedLevelIds) {
            throw UnauthorizedException("error.permission.exams_access_denied")
        }
        return scope
    }

    @Transactional(readOnly = true)
    fun requireStudyLevelAccess(callerId: UUID, levelId: Long): ExamAccessScope {
        val scope = requireAnyStudyManagementAccess(callerId)
        if (!scope.isFullAccess && levelId !in scope.allowedLevelIds) {
            throw UnauthorizedException("error.permission.exams_access_denied")
        }
        return scope
    }

    @Transactional(readOnly = true)
    fun requireExamAccess(callerId: UUID, examId: Long): ExamAccessScope {
        val scope = requireAnyExamManagementAccess(callerId)
        if (scope.isFullAccess) {
            return scope
        }
        val levelId = examRepository.findLevelIdById(examId) ?: throw ExamNotFoundException()
        if (levelId !in scope.allowedLevelIds) {
            throw UnauthorizedException("error.permission.exams_access_denied")
        }
        return scope
    }

    @Transactional(readOnly = true)
    fun requireQuestionAccess(callerId: UUID, questionId: Long): ExamAccessScope {
        val scope = requireAnyExamManagementAccess(callerId)
        if (scope.isFullAccess) {
            return scope
        }
        val levelId = questionBankRepository.findLevelIdById(questionId) ?: throw BankQuestionNotFoundException()
        if (levelId !in scope.allowedLevelIds) {
            throw UnauthorizedException("error.permission.exams_access_denied")
        }
        return scope
    }
}
