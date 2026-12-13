package org.teEcclesia.materials.integration

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.data.domain.PageRequest
import org.springframework.test.context.ActiveProfiles
import org.springframework.transaction.annotation.Transactional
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
import org.teEcclesia.materials.api.dto.request.PublishMaterialRequest
import org.teEcclesia.materials.api.dto.request.RecordMaterialInteractionRequest
import org.teEcclesia.materials.entity.enums.MaterialInteractionType
import org.teEcclesia.materials.entity.enums.MaterialStudentFilterStatus
import org.teEcclesia.materials.service.MaterialAdminService
import org.teEcclesia.materials.service.MaterialInsightsService
import org.teEcclesia.materials.service.MaterialStudentService
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

@SpringBootTest(classes = [MaterialsTestApplication::class])
@ActiveProfiles("test")
@Transactional
class MaterialInsightsServiceIntegrationTest {

    @Autowired
    private lateinit var materialAdminService: MaterialAdminService

    @Autowired
    private lateinit var materialStudentService: MaterialStudentService

    @Autowired
    private lateinit var materialInsightsService: MaterialInsightsService

    @Autowired
    private lateinit var userRepository: UserRepository

    @Autowired
    private lateinit var levelRepository: DeaconsSchoolLevelRepository

    @Autowired
    private lateinit var yearRepository: DeaconsSchoolYearRepository

    @Autowired
    private lateinit var deaconsSchoolRecordRepository: DeaconsSchoolRecordRepository

    @Test
    fun `overview, students list, and activity log aggregate accurately`() {
        val level = levelRepository.save(DeaconsSchoolLevel(name = "Level Insights"))
        val year = yearRepository.save(DeaconsSchoolYear(name = "Year Insights"))

        val admin = userRepository.save(createUser(UserRole.ADMIN, null, null, "A"))
        val student1 = userRepository.save(createUser(UserRole.MAKHDOOM, level, year, "S1"))
        val student2 = userRepository.save(createUser(UserRole.MAKHDOOM, level, year, "S2"))
        listOf(student1, student2).forEach { s ->
            deaconsSchoolRecordRepository.save(
                DeaconsSchoolRecord(
                    user = s,
                    academicYear = 2026,
                    enrolled = true,
                    paid = true,
                    paidAmount = BigDecimal("100.00"),
                    status = DeaconsSchoolStatus.COMPLETED
                )
            )
        }

        val material = materialAdminService.createMaterial(
            admin.id,
            CreateMaterialRequest(
                title = "Insights Material",
                description = "Details",
                levelId = level.id,
                topicId = null,
                lessonId = null,
                linkedExamId = null,
                targetYearIds = listOf(year.id),
                pinnedByAdmin = false
            )
        )
        val link = materialAdminService.addLinkAttachment(
            admin.id,
            material.id,
            AddLinkAttachmentRequest("Video", "https://youtu.be/abc")
        )
        materialAdminService.publishMaterial(admin.id, material.id, PublishMaterialRequest(notifyStudents = false))

        materialStudentService.recordInteraction(
            student1.id,
            material.id,
            RecordMaterialInteractionRequest(MaterialInteractionType.OPEN_MATERIAL, null)
        )
        materialStudentService.recordInteraction(
            student1.id,
            material.id,
            RecordMaterialInteractionRequest(MaterialInteractionType.CLICK_LINK, link.id)
        )
        materialStudentService.toggleStudied(student1.id, material.id)

        val overview = materialInsightsService.getMaterialOverview(admin.id, material.id)
        assertThat(overview.eligibleStudentsCount).isEqualTo(2L)
        assertThat(overview.uniqueViewers).isEqualTo(1L)
        assertThat(overview.totalOpens).isEqualTo(1L)
        assertThat(overview.totalLinkClicks).isEqualTo(1L)
        assertThat(overview.studiedCount).isEqualTo(1L)
        assertThat(overview.studiedPercent).isEqualTo(50.0)
        assertThat(overview.attachments).hasSize(1)
        assertThat(overview.attachments.first().uniqueViewers).isEqualTo(1L)

        val notOpenedPage = materialInsightsService.getMaterialStudents(
            callerId = admin.id,
            materialId = material.id,
            yearId = year.id,
            status = MaterialStudentFilterStatus.NOT_OPENED,
            search = null,
            pageable = PageRequest.of(0, 20)
        )
        assertThat(notOpenedPage.totalElements).isEqualTo(1L)
        assertThat(notOpenedPage.content.first().userId).isEqualTo(student2.id)

        val logsPage = materialInsightsService.getMaterialActivityLog(
            callerId = admin.id,
            materialId = material.id,
            pageable = PageRequest.of(0, 20)
        )
        assertThat(logsPage.totalElements).isEqualTo(3L)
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
            nationalId = "9876543210$suffix",
            phone = "+2011000000$suffix",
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
