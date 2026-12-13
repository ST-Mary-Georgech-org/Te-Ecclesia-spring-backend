package org.teEcclesia.materials.service

import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.teEcclesia.identity.entity.enums.UserRole
import org.teEcclesia.identity.entity.enums.UserStatus
import org.teEcclesia.identity.repository.UserRepository
import org.teEcclesia.materials.api.dto.response.AttachmentInsightResponse
import org.teEcclesia.materials.api.dto.response.MaterialActivityLogResponse
import org.teEcclesia.materials.api.dto.response.MaterialInsightsOverviewResponse
import org.teEcclesia.materials.api.dto.response.MaterialStudentInsightResponse
import org.teEcclesia.materials.entity.MaterialActivityLog
import org.teEcclesia.materials.entity.enums.MaterialStudentFilterStatus
import org.teEcclesia.materials.exception.MaterialNotFoundException
import org.teEcclesia.materials.repository.MaterialActivityLogRepository
import org.teEcclesia.materials.repository.MaterialAttachmentInteractionRepository
import org.teEcclesia.materials.repository.MaterialAttachmentRepository
import org.teEcclesia.materials.repository.MaterialRepository
import org.teEcclesia.materials.repository.MaterialStudentStateRepository
import java.util.Locale
import java.util.UUID
import kotlin.math.round

@Service
class MaterialInsightsService(
    private val materialRepository: MaterialRepository,
    private val materialAttachmentRepository: MaterialAttachmentRepository,
    private val materialStudentStateRepository: MaterialStudentStateRepository,
    private val materialAttachmentInteractionRepository: MaterialAttachmentInteractionRepository,
    private val materialActivityLogRepository: MaterialActivityLogRepository,
    private val materialAuthorizationService: MaterialAuthorizationService,
    private val userRepository: UserRepository
) {

    @Transactional(readOnly = true)
    fun getMaterialOverview(callerId: UUID, materialId: Long): MaterialInsightsOverviewResponse {
        materialAuthorizationService.requireMaterialAccess(callerId, materialId)
        val material = materialRepository.findWithDetailsById(materialId)
            ?: throw MaterialNotFoundException()

        val targetYearIds = material.targetYears.map { it.id }
        val hasTargetYears = targetYearIds.isNotEmpty()
        val effectiveYearIds = if (hasTargetYears) targetYearIds else listOf(-1L)

        val eligibleCount = materialRepository.countEligibleStudents(
            levelId = material.level.id,
            hasTargetYears = hasTargetYears,
            targetYearIds = effectiveYearIds,
            approvedStatus = UserStatus.APPROVED,
            studentRole = UserRole.MAKHDOOM
        )

        val overviewStats = materialStudentStateRepository.findOverviewStatsByMaterialId(materialId)
        val attachments = materialAttachmentRepository.findAllByMaterialIdOrderByDisplayOrderAscIdAsc(materialId)
        val statsByAttachmentId = materialAttachmentInteractionRepository
            .findStatsByMaterialId(materialId)
            .associateBy { it.getAttachmentId() }

        val studiedPercent = if (eligibleCount <= 0L) {
            0.0
        } else {
            round((overviewStats.getStudiedCount().toDouble() / eligibleCount.toDouble()) * 10000.0) / 100.0
        }

        val attachmentInsights = attachments.map { attachment ->
            val stats = statsByAttachmentId[attachment.id]
            AttachmentInsightResponse(
                attachmentId = attachment.id,
                title = attachment.title,
                attachmentType = attachment.attachmentType,
                uniqueViewers = stats?.getUniqueViewers() ?: 0L,
                totalOpens = stats?.getTotalOpens() ?: 0L,
                uniqueDownloaders = stats?.getUniqueDownloaders() ?: 0L,
                totalDownloads = stats?.getTotalDownloads() ?: 0L
            )
        }

        return MaterialInsightsOverviewResponse(
            materialId = material.id,
            materialTitle = material.title,
            eligibleStudentsCount = eligibleCount,
            uniqueViewers = overviewStats.getUniqueViewers(),
            totalOpens = overviewStats.getTotalOpens(),
            uniqueDownloaders = overviewStats.getUniqueDownloaders(),
            totalDownloads = overviewStats.getTotalDownloads(),
            totalLinkClicks = overviewStats.getTotalLinkClicks(),
            studiedCount = overviewStats.getStudiedCount(),
            studiedPercent = studiedPercent,
            attachments = attachmentInsights
        )
    }

    @Transactional(readOnly = true)
    fun getMaterialStudents(
        callerId: UUID,
        materialId: Long,
        yearId: Long?,
        status: MaterialStudentFilterStatus,
        search: String?,
        pageable: Pageable
    ): Page<MaterialStudentInsightResponse> {
        materialAuthorizationService.requireMaterialAccess(callerId, materialId)
        val material = materialRepository.findWithDetailsById(materialId)
            ?: throw MaterialNotFoundException()

        val targetYearIds = material.targetYears.map { it.id }
        val hasTargetYears = targetYearIds.isNotEmpty()
        val effectiveYearIds = if (hasTargetYears) targetYearIds else listOf(-1L)
        val searchPattern = search?.trim()?.takeIf { it.isNotEmpty() }?.lowercase(Locale.ROOT)?.let { "%$it%" }
        val statusMode = when (status) {
            MaterialStudentFilterStatus.ALL -> 0
            MaterialStudentFilterStatus.OPENED -> 1
            MaterialStudentFilterStatus.NOT_OPENED -> 2
            MaterialStudentFilterStatus.STUDIED -> 3
            MaterialStudentFilterStatus.BOOKMARKED -> 4
        }

        return materialRepository.findEligibleStudentsPage(
            materialId = materialId,
            levelId = material.level.id,
            hasTargetYears = hasTargetYears,
            targetYearIds = effectiveYearIds,
            approvedStatus = UserStatus.APPROVED,
            studentRole = UserRole.MAKHDOOM,
            yearIdFilter = yearId,
            statusMode = statusMode,
            searchPattern = searchPattern,
            pageable = pageable
        ).map { row ->
            MaterialStudentInsightResponse(
                userId = row.getUserId(),
                code = row.getCode(),
                displayName = row.getDisplayName(),
                fullName = "${row.getFirstName()} ${row.getSecondName()} ${row.getThirdName()} ${row.getLastName()}",
                imageUrl = row.getImageUrl(),
                yearId = row.getYearId(),
                yearName = row.getYearName(),
                firstOpenedAt = row.getFirstOpenedAt(),
                lastOpenedAt = row.getLastOpenedAt(),
                openCount = row.getOpenCount() ?: 0,
                downloadCount = row.getDownloadCount() ?: 0,
                linkClickCount = row.getLinkClickCount() ?: 0,
                studied = row.getStudiedAt() != null,
                studiedAt = row.getStudiedAt(),
                bookmarked = row.getBookmarkedAt() != null,
                bookmarkedAt = row.getBookmarkedAt()
            )
        }
    }

    @Transactional(readOnly = true)
    fun getMaterialActivityLog(
        callerId: UUID,
        materialId: Long,
        pageable: Pageable
    ): Page<MaterialActivityLogResponse> {
        materialAuthorizationService.requireMaterialAccess(callerId, materialId)
        val page = materialActivityLogRepository.findByMaterialIdSnapshotOrderByCreatedAtDesc(materialId, pageable)
        return mapActivityLogs(page)
    }

    @Transactional(readOnly = true)
    fun getLevelActivityLog(
        callerId: UUID,
        levelId: Long,
        pageable: Pageable
    ): Page<MaterialActivityLogResponse> {
        materialAuthorizationService.requireLevelAccess(callerId, levelId)
        val page = materialActivityLogRepository.findByLevelIdOrderByCreatedAtDesc(levelId, pageable)
        return mapActivityLogs(page)
    }

    private fun mapActivityLogs(page: Page<MaterialActivityLog>): Page<MaterialActivityLogResponse> {
        val actorIds = page.content.map { it.actorUserId }.distinct()
        val actorNamesById = if (actorIds.isEmpty()) {
            emptyMap()
        } else {
            userRepository.findAllById(actorIds).associate { it.id to it.displayName }
        }
        return page.map { log ->
            MaterialActivityLogResponse(
                id = log.id,
                materialId = log.materialIdSnapshot,
                materialTitle = log.materialTitleSnapshot,
                levelId = log.levelId,
                actorUserId = log.actorUserId,
                actorName = actorNamesById[log.actorUserId] ?: "",
                action = log.action,
                details = log.details,
                createdAt = log.createdAt
            )
        }
    }
}
