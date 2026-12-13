package org.teEcclesia.materials.integration

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.data.domain.PageRequest
import org.springframework.test.context.ActiveProfiles
import org.springframework.transaction.annotation.Transactional
import org.teEcclesia.exams.entity.QuestionTopic
import org.teEcclesia.exams.repository.QuestionTopicRepository
import org.teEcclesia.identity.entity.DeaconsSchoolRecord
import org.teEcclesia.identity.entity.User
import org.teEcclesia.identity.entity.enums.DeaconsSchoolStatus
import org.teEcclesia.identity.entity.enums.Gender
import org.teEcclesia.identity.entity.enums.UserRole
import org.teEcclesia.identity.entity.enums.UserStatus
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolLevel
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolYear
import org.teEcclesia.identity.repository.DeaconsSchoolLevelRepository
import org.teEcclesia.identity.repository.DeaconsSchoolRecordRepository
import org.teEcclesia.identity.repository.DeaconsSchoolYearRepository
import org.teEcclesia.identity.repository.UserRepository
import org.teEcclesia.materials.MaterialsTestApplication
import org.teEcclesia.materials.api.dto.request.AddLinkAttachmentRequest
import org.teEcclesia.materials.api.dto.request.CreateMaterialRequest
import org.teEcclesia.materials.api.dto.request.OfflineSyncRequest
import org.teEcclesia.materials.api.dto.request.PublishMaterialRequest
import org.teEcclesia.materials.api.dto.request.RecordMaterialInteractionRequest
import org.teEcclesia.materials.entity.enums.MaterialAttachmentType
import org.teEcclesia.materials.entity.enums.MaterialInteractionType
import org.teEcclesia.materials.service.MaterialAdminService
import org.teEcclesia.materials.service.MaterialStudentService
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

@SpringBootTest(classes = [MaterialsTestApplication::class])
@ActiveProfiles("test")
@Transactional
class MaterialStudentServiceIntegrationTest {

    @Autowired
    private lateinit var materialAdminService: MaterialAdminService

    @Autowired
    private lateinit var materialStudentService: MaterialStudentService

    @Autowired
    private lateinit var userRepository: UserRepository

    @Autowired
    private lateinit var levelRepository: DeaconsSchoolLevelRepository

    @Autowired
    private lateinit var yearRepository: DeaconsSchoolYearRepository

    @Autowired
    private lateinit var deaconsSchoolRecordRepository: DeaconsSchoolRecordRepository

    @Autowired
    private lateinit var questionTopicRepository: QuestionTopicRepository

    @Test
    fun `student filters, toggleStudied, toggleBookmark, myProgress, and offlineSync work end-to-end`() {
        val level = levelRepository.save(DeaconsSchoolLevel(name = "Level A"))
        val year1 = yearRepository.save(DeaconsSchoolYear(name = "Year 1"))
        val topic = questionTopicRepository.save(QuestionTopic(level = level, name = "Hymns"))

        val admin = userRepository.save(createUser(role = UserRole.ADMIN, level = null, year = null, suffix = "1"))
        val student = userRepository.save(createUser(role = UserRole.MAKHDOOM, level = level, year = year1, suffix = "2"))
        deaconsSchoolRecordRepository.save(
            DeaconsSchoolRecord(
                user = student,
                academicYear = 2026,
                enrolled = true,
                paid = true,
                paidAmount = BigDecimal("100.00"),
                status = DeaconsSchoolStatus.COMPLETED
            )
        )

        val m1 = materialAdminService.createMaterial(
            admin.id,
            CreateMaterialRequest(
                title = "Tasbeha Intro",
                description = "Coptic notes",
                levelId = level.id,
                topicId = topic.id,
                lessonId = null,
                linkedExamId = null,
                targetYearIds = listOf(year1.id),
                pinnedByAdmin = true
            )
        )
        val att1 = materialAdminService.addLinkAttachment(
            admin.id,
            m1.id,
            AddLinkAttachmentRequest(title = "Audio Link", url = "https://soundcloud.com/test/track")
        )
        materialAdminService.publishMaterial(admin.id, m1.id, PublishMaterialRequest(notifyStudents = false))

        val m2 = materialAdminService.createMaterial(
            admin.id,
            CreateMaterialRequest(
                title = "Archived Material",
                description = null,
                levelId = level.id,
                topicId = topic.id,
                lessonId = null,
                linkedExamId = null,
                targetYearIds = emptyList(),
                pinnedByAdmin = false
            )
        )
        val att2 = materialAdminService.addLinkAttachment(
            admin.id,
            m2.id,
            AddLinkAttachmentRequest(title = "Old Link", url = "https://youtube.com/watch?v=old")
        )
        materialAdminService.publishMaterial(admin.id, m2.id, PublishMaterialRequest(notifyStudents = false))
        materialAdminService.archiveMaterial(admin.id, m2.id)

        val listPage = materialStudentService.getMaterialsPage(
            callerId = student.id,
            levelId = null,
            topicId = topic.id,
            lessonId = null,
            attachmentType = MaterialAttachmentType.LINK,
            bookmarkedOnly = false,
            studied = null,
            search = "Tasbeha",
            pageable = PageRequest.of(0, 20)
        )
        assertThat(listPage.totalElements).isEqualTo(1L)
        assertThat(listPage.content.first().id).isEqualTo(m1.id)

        materialStudentService.recordInteraction(
            student.id,
            m1.id,
            RecordMaterialInteractionRequest(MaterialInteractionType.CLICK_LINK, att1.id)
        )
        val studiedToggle = materialStudentService.toggleStudied(student.id, m1.id)
        assertThat(studiedToggle.studied).isTrue()

        val bookmarkToggle = materialStudentService.toggleBookmark(student.id, m1.id)
        assertThat(bookmarkToggle.bookmarked).isTrue()

        val bookmarkedPage = materialStudentService.getMaterialsPage(
            callerId = student.id,
            levelId = null,
            topicId = null,
            lessonId = null,
            attachmentType = null,
            bookmarkedOnly = true,
            studied = true,
            search = null,
            pageable = PageRequest.of(0, 20)
        )
        assertThat(bookmarkedPage.totalElements).isEqualTo(1L)

        val progress = materialStudentService.getMyProgress(student.id, null)
        assertThat(progress.totalMaterials).isEqualTo(1)
        assertThat(progress.studiedMaterials).isEqualTo(1)
        assertThat(progress.progressPercent).isEqualTo(100.0)
        assertThat(progress.topics).hasSize(1)
        assertThat(progress.topics.first().topicName).isEqualTo("Hymns")

        val sync = materialStudentService.offlineSync(
            student.id,
            OfflineSyncRequest(
                materialIds = listOf(m1.id, m2.id, 888888L),
                attachmentIds = listOf(att1.id, att2.id, 999999L)
            )
        )
        assertThat(sync.removedMaterialIds).containsExactly(m2.id, 888888L)
        assertThat(sync.removedAttachmentIds).containsExactly(att2.id, 999999L)

        materialAdminService.deleteMaterial(admin.id, m1.id)
        val afterDeletePage = materialStudentService.getMaterialsPage(
            callerId = student.id,
            levelId = null,
            topicId = null,
            lessonId = null,
            attachmentType = null,
            bookmarkedOnly = false,
            studied = null,
            search = null,
            pageable = PageRequest.of(0, 20)
        )
        assertThat(afterDeletePage.totalElements).isEqualTo(0L)
    }

    private fun createUser(
        role: UserRole,
        level: DeaconsSchoolLevel?,
        year: DeaconsSchoolYear?,
        suffix: String
    ): User {
        val id = UUID.randomUUID()
        return User(
            id = id,
            firstName = "Test",
            secondName = "User",
            thirdName = "Name",
            lastName = suffix,
            displayName = "Test User $suffix",
            nationalId = "1234567890123$suffix",
            phone = "+20100000000$suffix",
            passwordHash = "hash",
            birthDate = LocalDate.of(2005, 1, 1),
            buildingNo = "1",
            street = "Main",
            area = "Area",
            floor = "1",
            specialMark = "Mark",
            gender = Gender.MALE,
            role = role,
            status = UserStatus.APPROVED,
            deaconsSchoolLevel = level,
            deaconsSchoolYear = year
        )
    }
}
