package org.teEcclesia.exams.service

import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.teEcclesia.exams.repository.ExamRepository
import org.teEcclesia.exams.repository.QuestionBankRepository
import org.teEcclesia.identity.entity.KhademProfile
import org.teEcclesia.identity.entity.User
import org.teEcclesia.identity.entity.enums.Gender
import org.teEcclesia.identity.entity.enums.UserRole
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolLevel
import org.teEcclesia.identity.entity.lookups.EducationalStage
import org.teEcclesia.identity.exception.UnauthorizedException
import org.teEcclesia.identity.repository.KhademProfileRepository
import org.teEcclesia.identity.repository.UserRepository
import java.time.LocalDate
import java.util.UUID

class ExamAuthorizationServiceTest {

    private val userRepository: UserRepository = mockk()
    private val khademProfileRepository: KhademProfileRepository = mockk()
    private val examRepository: ExamRepository = mockk()
    private val questionBankRepository: QuestionBankRepository = mockk()

    private val service = ExamAuthorizationService(
        userRepository = userRepository,
        khademProfileRepository = khademProfileRepository,
        examRepository = examRepository,
        questionBankRepository = questionBankRepository
    )

    @Test
    fun `admin receives full access scope`() {
        val adminId = UUID.randomUUID()
        every { userRepository.findRoleById(adminId) } returns UserRole.ADMIN

        val scope = service.requireAnyExamManagementAccess(adminId)

        assertThat(scope.isFullAccess).isTrue()
        assertThat(scope.allowedLevelIds).isEmpty()
    }

    @Test
    fun `non-khadem non-admin is denied`() {
        val studentId = UUID.randomUUID()
        every { userRepository.findRoleById(studentId) } returns UserRole.MAKHDOOM

        assertThrows<UnauthorizedException> {
            service.requireAnyExamManagementAccess(studentId)
        }
    }

    @Test
    fun `khadem without canManageExams is denied`() {
        val khademId = UUID.randomUUID()
        every { userRepository.findRoleById(khademId) } returns UserRole.KHADEM
        every { khademProfileRepository.findWithExamPermissionsByUserId(khademId) } returns createProfile(
            userId = khademId,
            canManageExams = false,
            canManageAllExamLevels = false,
            levels = listOf(DeaconsSchoolLevel(id = 1L, name = "Level 1"))
        )

        assertThrows<UnauthorizedException> {
            service.requireAnyExamManagementAccess(khademId)
        }
    }

    @Test
    fun `khadem with canManageAllExamLevels receives full access`() {
        val khademId = UUID.randomUUID()
        every { userRepository.findRoleById(khademId) } returns UserRole.KHADEM
        every { khademProfileRepository.findWithExamPermissionsByUserId(khademId) } returns createProfile(
            userId = khademId,
            canManageExams = true,
            canManageAllExamLevels = true,
            levels = emptyList()
        )

        val scope = service.requireLevelAccess(khademId, 99L)

        assertThat(scope.isFullAccess).isTrue()
    }

    @Test
    fun `khadem with specific levels can access assigned level and exam but is denied others`() {
        val khademId = UUID.randomUUID()
        every { userRepository.findRoleById(khademId) } returns UserRole.KHADEM
        every { khademProfileRepository.findWithExamPermissionsByUserId(khademId) } returns createProfile(
            userId = khademId,
            canManageExams = true,
            canManageAllExamLevels = false,
            levels = listOf(DeaconsSchoolLevel(id = 5L, name = "Level 5"))
        )
        every { examRepository.findLevelIdById(10L) } returns 5L
        every { examRepository.findLevelIdById(11L) } returns 6L
        every { questionBankRepository.findLevelIdById(20L) } returns 5L
        every { questionBankRepository.findLevelIdById(21L) } returns 6L

        val scope = service.requireLevelAccess(khademId, 5L)
        assertThat(scope.isFullAccess).isFalse()
        assertThat(scope.allowedLevelIds).containsExactly(5L)

        service.requireExamAccess(khademId, 10L)
        service.requireQuestionAccess(khademId, 20L)

        assertThrows<UnauthorizedException> { service.requireLevelAccess(khademId, 6L) }
        assertThrows<UnauthorizedException> { service.requireExamAccess(khademId, 11L) }
        assertThrows<UnauthorizedException> { service.requireQuestionAccess(khademId, 21L) }
    }

    @Test
    fun `khadem with canManageExams true but no levels and no all-levels is denied`() {
        val khademId = UUID.randomUUID()
        every { userRepository.findRoleById(khademId) } returns UserRole.KHADEM
        every { khademProfileRepository.findWithExamPermissionsByUserId(khademId) } returns createProfile(
            userId = khademId,
            canManageExams = true,
            canManageAllExamLevels = false,
            levels = emptyList()
        )

        assertThrows<UnauthorizedException> {
            service.requireAnyExamManagementAccess(khademId)
        }
    }

    private fun createProfile(
        userId: UUID,
        canManageExams: Boolean,
        canManageAllExamLevels: Boolean,
        levels: List<DeaconsSchoolLevel>
    ): KhademProfile {
        val user = User(
            id = userId,
            firstName = "Test",
            secondName = "Khadem",
            thirdName = "User",
            lastName = "One",
            displayName = "Test Khadem",
            nationalId = "12345678901234",
            phone = "01000000000",
            passwordHash = "hash",
            birthDate = LocalDate.of(1995, 1, 1),
            buildingNo = "1",
            street = "Street",
            area = "Area",
            floor = "1",
            specialMark = "Mark",
            gender = Gender.MALE,
            role = UserRole.KHADEM
        )
        val stage = EducationalStage(id = 1L, nameAr = "المرحلة", nameEn = "Stage")
        return KhademProfile(
            id = 1L,
            user = user,
            educationalStage = stage,
            canManageExams = canManageExams,
            canManageAllExamLevels = canManageAllExamLevels,
            responsibleDeaconsSchoolLevels = levels
        )
    }
}
