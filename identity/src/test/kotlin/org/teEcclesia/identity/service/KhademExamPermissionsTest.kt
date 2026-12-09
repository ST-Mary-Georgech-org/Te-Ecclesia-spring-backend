package org.teEcclesia.identity.service

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.registerKotlinModule
import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.crypto.password.PasswordEncoder
import org.teEcclesia.events.publisher.TeEcclesiaEventPublisher
import org.teEcclesia.identity.api.dto.request.AdminKhademProfileRequest
import org.teEcclesia.identity.api.dto.request.ApproveUserRequest
import org.teEcclesia.identity.api.dto.request.RegisterRequest
import org.teEcclesia.identity.entity.KhademProfile
import org.teEcclesia.identity.entity.User
import org.teEcclesia.identity.entity.enums.Gender
import org.teEcclesia.identity.entity.enums.UserRole
import org.teEcclesia.identity.entity.enums.UserStatus
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolLevel
import org.teEcclesia.identity.entity.lookups.EducationalStage
import org.teEcclesia.identity.repository.AreaRepository
import org.teEcclesia.identity.repository.DeaconsSchoolLevelRepository
import org.teEcclesia.identity.repository.DeaconsSchoolRecordRepository
import org.teEcclesia.identity.repository.DeaconsSchoolYearRepository
import org.teEcclesia.identity.repository.EducationalStageRepository
import org.teEcclesia.identity.repository.EducationalYearRepository
import org.teEcclesia.identity.repository.RankRepository
import org.teEcclesia.identity.repository.UserRepository
import org.teEcclesia.storage.service.ImageStorageService
import java.time.LocalDate
import java.util.Optional
import java.util.UUID

class KhademExamPermissionsTest {

    private val userRepository: UserRepository = mockk(relaxed = true)
    private val imageStorageService: ImageStorageService = mockk(relaxed = true)
    private val eventPublisher: TeEcclesiaEventPublisher = mockk(relaxed = true)
    private val parentProfileService: ParentProfileService = mockk(relaxed = true)
    private val userCodeGenerator: UserCodeGenerator = mockk(relaxed = true)
    private val passwordEncoder: PasswordEncoder = mockk(relaxed = true)
    private val educationalStageRepository: EducationalStageRepository = mockk(relaxed = true)
    private val educationalYearRepository: EducationalYearRepository = mockk(relaxed = true)
    private val areaRepository: AreaRepository = mockk(relaxed = true)
    private val rankRepository: RankRepository = mockk(relaxed = true)
    private val authService: AuthService = mockk(relaxed = true)
    private val userValidationHelper: UserValidationHelper = mockk(relaxed = true)
    private val systemSettingService: SystemSettingService = mockk(relaxed = true)
    private val deaconsSchoolRecordRepository: DeaconsSchoolRecordRepository = mockk(relaxed = true)
    private val deaconsSchoolLevelRepository: DeaconsSchoolLevelRepository = mockk(relaxed = true)
    private val deaconsSchoolYearRepository: DeaconsSchoolYearRepository = mockk(relaxed = true)

    private lateinit var userService: UserService

    @BeforeEach
    fun setUp() {
        SecurityContextHolder.clearContext()
        every { userRepository.getReferenceById(any()) } returns mockk(relaxed = true)
        userService = UserService(
            userRepository = userRepository,
            imageStorageService = imageStorageService,
            eventPublisher = eventPublisher,
            parentProfileService = parentProfileService,
            userCodeGenerator = userCodeGenerator,
            passwordEncoder = passwordEncoder,
            educationalStageRepository = educationalStageRepository,
            educationalYearRepository = educationalYearRepository,
            areaRepository = areaRepository,
            rankRepository = rankRepository,
            authService = authService,
            userValidationHelper = userValidationHelper,
            systemSettingService = systemSettingService,
            deaconsSchoolRecordRepository = deaconsSchoolRecordRepository,
            deaconsSchoolLevelRepository = deaconsSchoolLevelRepository,
            deaconsSchoolYearRepository = deaconsSchoolYearRepository,
            cdnEndpoint = "http://localhost:8080",
            profileImageDirectory = "profiles",
            documentsDirectory = "documents"
        )
    }

    @AfterEach
    fun tearDown() {
        SecurityContextHolder.clearContext()
    }

    @Test
    fun `AdminKhademProfileRequest deserializes omitted exam permission fields as null`() {
        val mapper = ObjectMapper().registerKotlinModule()
        val legacyJson = """{"canApproveRequests":true,"responsibleStageIds":[1],"responsibleYearIds":[]}"""

        val request = mapper.readValue(legacyJson, AdminKhademProfileRequest::class.java)

        assertThat(request.canApproveRequests).isTrue()
        assertThat(request.responsibleStageIds).containsExactly(1L)
        assertThat(request.canManageExams).isNull()
        assertThat(request.canManageAllExamLevels).isNull()
        assertThat(request.responsibleDeaconsSchoolLevelIds).isNull()
    }

    @Test
    fun `admin can grant scoped exam permissions via batch level lookup`() {
        val adminId = UUID.randomUUID()
        val stage = EducationalStage(id = 1L, nameAr = "ابتدائي", nameEn = "Primary")
        val level1 = DeaconsSchoolLevel(id = 10L, name = "Level 1")
        val level2 = DeaconsSchoolLevel(id = 20L, name = "Level 2")
        val target = buildKhademUser(
            stage = stage,
            canManageExams = false,
            canManageAllExamLevels = false,
            levels = emptyList()
        )

        setAuthRole(adminId, UserRole.ADMIN)
        every { userRepository.findProfileById(target.id) } returns target
        every { deaconsSchoolLevelRepository.findAllById(listOf(10L, 20L)) } returns listOf(level1, level2)
        val savedSlot = slot<User>()
        every { userRepository.save(capture(savedSlot)) } answers { savedSlot.captured }

        val request = ApproveUserRequest(
            updateProfileData = buildRegisterRequest(
                target,
                AdminKhademProfileRequest(
                    canApproveRequests = false,
                    responsibleStageIds = emptyList(),
                    responsibleYearIds = emptyList(),
                    canManageExams = true,
                    canManageAllExamLevels = false,
                    responsibleDeaconsSchoolLevelIds = listOf(10L, 20L)
                )
            )
        )

        userService.updateUserByAdminOrKhadem(adminId, target.id, request)

        verify(exactly = 1) { deaconsSchoolLevelRepository.findAllById(listOf(10L, 20L)) }
        val savedKhadem = savedSlot.captured.khademProfile
        assertThat(savedKhadem?.canManageExams).isTrue()
        assertThat(savedKhadem?.canManageAllExamLevels).isFalse()
        assertThat(savedKhadem?.responsibleDeaconsSchoolLevels).containsExactly(level1, level2)
    }

    @Test
    fun `admin omitting exam permission fields preserves existing DB values`() {
        val adminId = UUID.randomUUID()
        val stage = EducationalStage(id = 1L, nameAr = "ابتدائي", nameEn = "Primary")
        val existingLevel = DeaconsSchoolLevel(id = 10L, name = "Level 1")
        val target = buildKhademUser(
            stage = stage,
            canManageExams = true,
            canManageAllExamLevels = false,
            levels = listOf(existingLevel)
        )

        setAuthRole(adminId, UserRole.ADMIN)
        every { userRepository.findProfileById(target.id) } returns target
        val savedSlot = slot<User>()
        every { userRepository.save(capture(savedSlot)) } answers { savedSlot.captured }

        val request = ApproveUserRequest(
            updateProfileData = buildRegisterRequest(
                target,
                AdminKhademProfileRequest(
                    canApproveRequests = true,
                    responsibleStageIds = emptyList(),
                    responsibleYearIds = emptyList(),
                    canManageExams = null,
                    canManageAllExamLevels = null,
                    responsibleDeaconsSchoolLevelIds = null
                )
            )
        )

        userService.updateUserByAdminOrKhadem(adminId, target.id, request)

        val savedKhadem = savedSlot.captured.khademProfile
        assertThat(savedKhadem?.canApproveRequests).isTrue()
        assertThat(savedKhadem?.canManageExams).isTrue()
        assertThat(savedKhadem?.canManageAllExamLevels).isFalse()
        assertThat(savedKhadem?.responsibleDeaconsSchoolLevels).containsExactly(existingLevel)
    }

    @Test
    fun `admin granting exam management without all-levels or specific levels throws error`() {
        val adminId = UUID.randomUUID()
        val stage = EducationalStage(id = 1L, nameAr = "ابتدائي", nameEn = "Primary")
        val target = buildKhademUser(
            stage = stage,
            canManageExams = false,
            canManageAllExamLevels = false,
            levels = emptyList()
        )

        setAuthRole(adminId, UserRole.ADMIN)
        every { userRepository.findProfileById(target.id) } returns target

        val request = ApproveUserRequest(
            updateProfileData = buildRegisterRequest(
                target,
                AdminKhademProfileRequest(
                    canApproveRequests = false,
                    responsibleStageIds = emptyList(),
                    responsibleYearIds = emptyList(),
                    canManageExams = true,
                    canManageAllExamLevels = false,
                    responsibleDeaconsSchoolLevelIds = emptyList()
                )
            )
        )

        val ex = assertThrows<IllegalArgumentException> {
            userService.updateUserByAdminOrKhadem(adminId, target.id, request)
        }
        assertThat(ex.message).isEqualTo("error.permission.exam_levels_required")
    }

    @Test
    fun `khadem approver cannot modify exam management permissions`() {
        val stage = EducationalStage(id = 1L, nameAr = "ابتدائي", nameEn = "Primary")
        val caller = buildKhademUser(
            stage = stage,
            canManageExams = false,
            canManageAllExamLevels = false,
            levels = emptyList(),
            canApproveRequests = true,
            responsibleStages = listOf(stage)
        )
        val target = buildKhademUser(
            stage = stage,
            canManageExams = false,
            canManageAllExamLevels = false,
            levels = emptyList(),
            status = UserStatus.PENDING_APPROVAL
        )

        setAuthRole(caller.id, UserRole.KHADEM)
        every { userRepository.findProfileById(caller.id) } returns caller
        every { userRepository.findRoleById(caller.id) } returns UserRole.KHADEM
        every { userRepository.findProfileById(target.id) } returns target
        val savedSlot = slot<User>()
        every { userRepository.save(capture(savedSlot)) } answers { savedSlot.captured }

        val request = ApproveUserRequest(
            customCode = "K12345678",
            updateProfileData = buildRegisterRequest(
                target,
                AdminKhademProfileRequest(
                    canApproveRequests = false,
                    responsibleStageIds = emptyList(),
                    responsibleYearIds = emptyList(),
                    canManageExams = true,
                    canManageAllExamLevels = true,
                    responsibleDeaconsSchoolLevelIds = listOf(10L)
                )
            )
        )

        userService.approveUser(
            userId = target.id,
            request = request,
            callerId = caller.id
        )

        val savedKhadem = savedSlot.captured.khademProfile
        assertThat(savedKhadem?.canManageExams).isFalse()
        assertThat(savedKhadem?.canManageAllExamLevels).isFalse()
        assertThat(savedKhadem?.responsibleDeaconsSchoolLevels).isEmpty()
    }

    private fun setAuthRole(userId: UUID, role: UserRole) {
        SecurityContextHolder.getContext().authentication = UsernamePasswordAuthenticationToken(
            userId,
            null,
            listOf(SimpleGrantedAuthority("ROLE_${role.name}"))
        )
    }

    private fun buildKhademUser(
        stage: EducationalStage,
        canManageExams: Boolean,
        canManageAllExamLevels: Boolean,
        levels: List<DeaconsSchoolLevel>,
        canApproveRequests: Boolean = false,
        responsibleStages: List<EducationalStage> = emptyList(),
        status: UserStatus = UserStatus.APPROVED
    ): User {
        val userId = UUID.randomUUID()
        val user = User(
            id = userId,
            code = "K00000001",
            firstName = "Mina",
            secondName = "George",
            thirdName = "Nabil",
            lastName = "Bishoy",
            displayName = "Mina",
            nationalId = "29001010101010",
            birthDate = LocalDate.of(1995, 1, 1),
            gender = Gender.MALE,
            phone = "01000000000",
            passwordHash = "hashed",
            buildingNo = "1",
            street = "Street",
            area = "Area",
            floor = "1",
            specialMark = "Mark",
            role = UserRole.KHADEM,
            status = status,
            isPhoneVerified = true
        )
        val profile = KhademProfile(
            id = 100L,
            user = user,
            educationalStage = stage,
            canApproveRequests = canApproveRequests,
            responsibleStages = responsibleStages,
            canManageExams = canManageExams,
            canManageAllExamLevels = canManageAllExamLevels,
            responsibleDeaconsSchoolLevels = levels
        )
        return user.copy(khademProfile = profile)
    }

    private fun buildRegisterRequest(user: User, adminKhademProfile: AdminKhademProfileRequest): RegisterRequest {
        return RegisterRequest(
            firstName = user.firstName,
            secondName = user.secondName,
            thirdName = user.thirdName,
            lastName = user.lastName,
            displayName = user.displayName,
            nationalId = user.nationalId,
            phone = user.phone,
            buildingNo = user.buildingNo,
            street = user.street,
            area = user.area,
            floor = user.floor,
            specialMark = user.specialMark,
            role = user.role,
            adminKhademProfile = adminKhademProfile
        )
    }
}
