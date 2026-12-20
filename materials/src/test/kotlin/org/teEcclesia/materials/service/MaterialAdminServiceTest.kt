package org.teEcclesia.materials.service

import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.context.ApplicationEventPublisher
import org.springframework.mock.web.MockMultipartFile
import org.teEcclesia.events.notifications.UserNotificationsEvent
import org.teEcclesia.events.publisher.TeEcclesiaEventPublisher
import org.teEcclesia.exams.repository.ExamRepository
import org.teEcclesia.exams.repository.QuestionTopicLessonRepository
import org.teEcclesia.exams.repository.QuestionTopicRepository
import org.teEcclesia.identity.entity.KhademProfile
import org.teEcclesia.identity.entity.User
import org.teEcclesia.identity.entity.enums.UserRole
import org.teEcclesia.identity.entity.enums.UserStatus
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolLevel
import org.teEcclesia.identity.entity.lookups.EducationalStage
import org.teEcclesia.identity.exception.UnauthorizedException
import org.teEcclesia.identity.repository.DeaconsSchoolLevelRepository
import org.teEcclesia.identity.repository.DeaconsSchoolYearRepository
import org.teEcclesia.identity.repository.KhademProfileRepository
import org.teEcclesia.identity.repository.UserRepository
import org.teEcclesia.materials.api.dto.request.AddLinkAttachmentRequest
import org.teEcclesia.materials.api.dto.request.PublishMaterialRequest
import org.teEcclesia.materials.entity.Material
import org.teEcclesia.materials.entity.MaterialAttachment
import org.teEcclesia.materials.entity.enums.MaterialAttachmentType
import org.teEcclesia.materials.entity.enums.MaterialLinkProvider
import org.teEcclesia.materials.entity.enums.MaterialStatus
import org.teEcclesia.materials.exception.MaterialStorageQuotaExceededException
import org.teEcclesia.materials.repository.MaterialActivityLogRepository
import org.teEcclesia.materials.repository.MaterialAttachmentInteractionRepository
import org.teEcclesia.materials.repository.MaterialAttachmentRepository
import org.teEcclesia.materials.repository.MaterialRepository
import org.teEcclesia.materials.repository.MaterialStudentStateRepository
import org.teEcclesia.storage.service.MaterialMediaStorageService
import java.time.Instant
import java.util.Optional
import java.util.UUID

class MaterialAdminServiceTest {

    private val materialRepository = mockk<MaterialRepository>()
    private val materialAttachmentRepository = mockk<MaterialAttachmentRepository>()
    private val materialAttachmentInteractionRepository = mockk<MaterialAttachmentInteractionRepository>(relaxed = true)
    private val materialStudentStateRepository = mockk<MaterialStudentStateRepository>(relaxed = true)
    private val materialActivityLogRepository = mockk<MaterialActivityLogRepository>().apply {
        every { save(any()) } answers { firstArg() }
    }
    private val userRepository = mockk<UserRepository>()
    private val khademProfileRepository = mockk<KhademProfileRepository>()
    private val materialAuthorizationService = MaterialAuthorizationService(
        userRepository = userRepository,
        khademProfileRepository = khademProfileRepository,
        materialRepository = materialRepository
    )
    private val storageProperties = MaterialStorageProperties(
        maxBytes = 7_516_192_768L,
        warningThresholdPercent = 80
    )
    private val materialStorageQuotaService = MaterialStorageQuotaService(
        materialAttachmentRepository = materialAttachmentRepository,
        storageProperties = storageProperties
    )
    private val materialMediaStorageService = mockk<MaterialMediaStorageService>(relaxed = true)
    private val deaconsSchoolLevelRepository = mockk<DeaconsSchoolLevelRepository>()
    private val deaconsSchoolYearRepository = mockk<DeaconsSchoolYearRepository>()
    private val questionTopicRepository = mockk<QuestionTopicRepository>()
    private val questionTopicLessonRepository = mockk<QuestionTopicLessonRepository>()
    private val examRepository = mockk<ExamRepository>()
    private val eventPublisher = mockk<TeEcclesiaEventPublisher>(relaxed = true)
    private val applicationEventPublisher = mockk<ApplicationEventPublisher>(relaxed = true)

    private val service = MaterialAdminService(
        materialRepository = materialRepository,
        materialAttachmentRepository = materialAttachmentRepository,
        materialAttachmentInteractionRepository = materialAttachmentInteractionRepository,
        materialStudentStateRepository = materialStudentStateRepository,
        materialActivityLogRepository = materialActivityLogRepository,
        materialAuthorizationService = materialAuthorizationService,
        materialStorageQuotaService = materialStorageQuotaService,
        materialMediaStorageService = materialMediaStorageService,
        deaconsSchoolLevelRepository = deaconsSchoolLevelRepository,
        deaconsSchoolYearRepository = deaconsSchoolYearRepository,
        questionTopicRepository = questionTopicRepository,
        questionTopicLessonRepository = questionTopicLessonRepository,
        examRepository = examRepository,
        eventPublisher = eventPublisher,
        applicationEventPublisher = applicationEventPublisher
    )

    @Test
    fun `khadem without canManageMaterials is denied`() {
        val callerId = UUID.randomUUID()
        val level = DeaconsSchoolLevel(id = 1L, name = "Level 1")
        val user = mockk<User>(relaxed = true)
        every { userRepository.findRoleById(callerId) } returns UserRole.KHADEM
        every { khademProfileRepository.findWithExamPermissionsByUserId(callerId) } returns KhademProfile(
            id = 10L,
            user = user,
            educationalStage = EducationalStage(id = 1L, nameAr = "Stage", nameEn = "Stage"),
            canManageExams = true,
            canManageMaterials = false,
            canManageAllExamLevels = true,
            responsibleDeaconsSchoolLevels = listOf(level)
        )

        assertThrows<UnauthorizedException> {
            materialAuthorizationService.requireLevelAccess(callerId, 1L)
        }
    }

    @Test
    fun `uploadAttachment throws MaterialStorageQuotaExceededException when 7GB cap reached`() {
        val callerId = UUID.randomUUID()
        val level = DeaconsSchoolLevel(id = 1L, name = "Level 1")
        val material = Material(
            id = 100L,
            title = "Hymn",
            level = level,
            createdBy = callerId,
            updatedBy = callerId
        )

        every { userRepository.findRoleById(callerId) } returns UserRole.ADMIN
        every { materialRepository.findLevelIdById(100L) } returns 1L
        every { materialRepository.findWithDetailsById(100L) } returns material
        every { materialAttachmentRepository.countByMaterialId(100L) } returns 0L
        every { materialAttachmentRepository.sumAllFileSizeBytes() } returns 7_516_192_768L

        val file = MockMultipartFile("file", "test.pdf", "application/pdf", ByteArray(1024))

        assertThrows<MaterialStorageQuotaExceededException> {
            service.uploadAttachment(callerId, 100L, MaterialAttachmentType.PDF, "PDF Title", null, file)
        }
        verify(exactly = 0) { materialMediaStorageService.uploadMaterialMedia(any(), any(), any(), any()) }
    }

    @Test
    fun `addLinkAttachment detects youtube provider`() {
        val callerId = UUID.randomUUID()
        val level = DeaconsSchoolLevel(id = 1L, name = "Level 1")
        val material = Material(
            id = 100L,
            title = "Hymn",
            level = level,
            createdBy = callerId,
            updatedBy = callerId
        )

        every { userRepository.findRoleById(callerId) } returns UserRole.ADMIN
        every { materialRepository.findLevelIdById(100L) } returns 1L
        every { materialRepository.findWithDetailsById(100L) } returns material
        every { materialAttachmentRepository.countByMaterialId(100L) } returns 0L
        every { materialAttachmentRepository.save(any()) } answers {
            firstArg<MaterialAttachment>().copy(id = 55L)
        }

        val response = service.addLinkAttachment(
            callerId,
            100L,
            AddLinkAttachmentRequest(title = "YouTube Video", url = "https://www.youtube.com/watch?v=123")
        )

        assertThat(response.linkProvider).isEqualTo(MaterialLinkProvider.YOUTUBE)
        assertThat(response.fileSizeBytes).isEqualTo(0L)
    }

    @Test
    fun `deleteAttachment deletes from R2 and logs activity`() {
        val callerId = UUID.randomUUID()
        val level = DeaconsSchoolLevel(id = 1L, name = "Level 1")
        val material = Material(
            id = 100L,
            title = "Hymn",
            level = level,
            createdBy = callerId,
            updatedBy = callerId
        )
        val attachment = MaterialAttachment(
            id = 55L,
            material = material,
            attachmentType = MaterialAttachmentType.PDF,
            title = "Notes",
            storagePath = "materials/1/100/file.pdf",
            fileSizeBytes = 1024L,
            uploadedBy = callerId
        )

        every { userRepository.findRoleById(callerId) } returns UserRole.ADMIN
        every { materialRepository.findLevelIdById(100L) } returns 1L
        every { materialAttachmentRepository.findById(55L) } returns Optional.of(attachment)
        every { materialAttachmentRepository.deleteById(55L) } returns Unit
        every { materialAttachmentRepository.flush() } returns Unit

        service.deleteAttachment(callerId, 100L, 55L)

        verify(exactly = 1) { materialAttachmentInteractionRepository.deleteAllByAttachmentId(55L) }
        verify(exactly = 1) { materialAttachmentRepository.deleteById(55L) }
        verify(exactly = 1) { materialMediaStorageService.deleteObject("materials/1/100/file.pdf") }
        verify(exactly = 1) { materialActivityLogRepository.save(any()) }
    }

    @Test
    fun `publishMaterial with notifyStudents publishes UserNotificationsEvent`() {
        val callerId = UUID.randomUUID()
        val studentId = UUID.randomUUID()
        val level = DeaconsSchoolLevel(id = 1L, name = "Level 1")
        val material = Material(
            id = 100L,
            title = "Coptic Lesson 1",
            level = level,
            status = MaterialStatus.DRAFT,
            createdBy = callerId,
            updatedBy = callerId
        )

        every { userRepository.findRoleById(callerId) } returns UserRole.ADMIN
        every { materialRepository.findLevelIdById(100L) } returns 1L
        every { materialRepository.findWithDetailsById(100L) } returns material
        every { materialRepository.save(any()) } answers { firstArg() }
        every {
            materialRepository.findEligibleStudentIds(
                levelId = 1L,
                hasTargetYears = false,
                targetYearIds = listOf(-1L),
                approvedStatus = UserStatus.APPROVED,
                studentRole = UserRole.MAKHDOOM
            )
        } returns listOf(studentId)
        every { materialAttachmentRepository.findAllByMaterialIdOrderByDisplayOrderAscIdAsc(100L) } returns emptyList()

        val eventSlot = slot<UserNotificationsEvent>()
        every { eventPublisher.publish(capture(eventSlot)) } returns Unit

        val response = service.publishMaterial(callerId, 100L, PublishMaterialRequest(notifyStudents = true))

        assertThat(response.status).isEqualTo(MaterialStatus.PUBLISHED)
        assertThat(eventSlot.captured.notifications).hasSize(1)
        assertThat(eventSlot.captured.notifications.first().dataPayload["action"]).isEqualTo("MATERIAL_PUBLISHED")
        assertThat(eventSlot.captured.notifications.first().dataPayload["materialId"]).isEqualTo("100")
    }
}
