package org.teEcclesia.materials.service

import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.teEcclesia.materials.entity.MaterialActivityLog
import org.teEcclesia.materials.entity.enums.MaterialActivityAction
import org.teEcclesia.materials.entity.enums.MaterialStatus
import org.teEcclesia.materials.repository.MaterialActivityLogRepository
import org.teEcclesia.materials.repository.MaterialRepository
import java.time.Instant

@Service
class MaterialSchedulerService(
    private val materialRepository: MaterialRepository,
    private val materialActivityLogRepository: MaterialActivityLogRepository,
    private val materialAdminService: MaterialAdminService
) {

    @Transactional(readOnly = true)
    fun findEarliestScheduledPublishAt(): Instant? {
        return materialRepository.findEarliestScheduledPublishAt(MaterialStatus.SCHEDULED)
    }

    @Transactional
    fun publishDueScheduledMaterials() {
        val now = Instant.now()
        val page = materialRepository.findDueScheduledMaterials(
            scheduledStatus = MaterialStatus.SCHEDULED,
            now = now,
            pageable = PageRequest.of(0, BATCH_SIZE)
        )

        page.content.forEach { material ->
            var published = materialRepository.save(
                material.copy(
                    status = MaterialStatus.PUBLISHED,
                    publishedAt = now,
                    scheduledPublishAt = null,
                    updatedAt = now
                )
            )
            if (published.notifyOnPublish && published.notificationSentAt == null) {
                published = materialAdminService.sendPublishedNotification(published, now)
            }
            materialActivityLogRepository.save(
                MaterialActivityLog(
                    materialIdSnapshot = published.id,
                    materialTitleSnapshot = published.title,
                    levelId = published.level.id,
                    actorUserId = published.updatedBy,
                    action = MaterialActivityAction.PUBLISHED,
                    details = null,
                    createdAt = now
                )
            )
        }
    }

    private companion object {
        const val BATCH_SIZE = 50
    }
}
