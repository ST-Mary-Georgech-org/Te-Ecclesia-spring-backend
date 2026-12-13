package org.teEcclesia.materials.service

import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Test
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.PageRequest
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolLevel
import org.teEcclesia.materials.entity.Material
import org.teEcclesia.materials.entity.enums.MaterialStatus
import org.teEcclesia.materials.repository.MaterialActivityLogRepository
import org.teEcclesia.materials.repository.MaterialRepository
import java.time.Instant
import java.util.UUID

class MaterialSchedulerServiceTest {

    private val materialRepository = mockk<MaterialRepository>()
    private val materialActivityLogRepository = mockk<MaterialActivityLogRepository>().apply {
        every { save(any()) } answers { firstArg() }
    }
    private val materialAdminService = mockk<MaterialAdminService>(relaxed = true)

    private val schedulerService = MaterialSchedulerService(
        materialRepository = materialRepository,
        materialActivityLogRepository = materialActivityLogRepository,
        materialAdminService = materialAdminService
    )

    @Test
    fun `publishDueScheduledMaterials publishes due materials and sends notification once`() {
        val actorId = UUID.randomUUID()
        val level = DeaconsSchoolLevel(id = 1L, name = "Level 1")
        val dueMaterial = Material(
            id = 200L,
            title = "Scheduled Hymn",
            level = level,
            status = MaterialStatus.SCHEDULED,
            scheduledPublishAt = Instant.now().minusSeconds(60),
            notifyOnPublish = true,
            notificationSentAt = null,
            createdBy = actorId,
            updatedBy = actorId
        )

        every {
            materialRepository.findDueScheduledMaterials(
                scheduledStatus = MaterialStatus.SCHEDULED,
                now = any(),
                pageable = PageRequest.of(0, 50)
            )
        } returns PageImpl(listOf(dueMaterial))
        every { materialRepository.save(any()) } answers { firstArg() }
        every { materialAdminService.sendPublishedNotification(any(), any()) } answers {
            firstArg<Material>().copy(notificationSentAt = secondArg())
        }

        schedulerService.publishDueScheduledMaterials()

        verify(exactly = 1) {
            materialRepository.save(match { it.status == MaterialStatus.PUBLISHED && it.scheduledPublishAt == null })
        }
        verify(exactly = 1) { materialAdminService.sendPublishedNotification(any(), any()) }
        verify(exactly = 1) { materialActivityLogRepository.save(any()) }
    }
}
