package org.teEcclesia.materials.service

import org.springframework.context.ApplicationEventPublisher
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager
import org.springframework.web.multipart.MultipartFile
import org.teEcclesia.events.notifications.NotificationDetails
import org.teEcclesia.events.notifications.UserNotificationsEvent
import org.teEcclesia.events.notifications.utils.NotificationMedium
import org.teEcclesia.events.notifications.utils.NotificationType
import org.teEcclesia.events.publisher.TeEcclesiaEventPublisher
import org.teEcclesia.exams.entity.Exam
import org.teEcclesia.exams.entity.QuestionTopic
import org.teEcclesia.exams.entity.QuestionTopicLesson
import org.teEcclesia.exams.exception.ExamNotFoundException
import org.teEcclesia.exams.exception.QuestionTopicLessonNotFoundException
import org.teEcclesia.exams.exception.QuestionTopicNotFoundException
import org.teEcclesia.exams.repository.ExamRepository
import org.teEcclesia.exams.repository.QuestionTopicLessonRepository
import org.teEcclesia.exams.repository.QuestionTopicRepository
import org.teEcclesia.identity.entity.enums.UserRole
import org.teEcclesia.identity.entity.enums.UserStatus
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolYear
import org.teEcclesia.identity.exception.ResourceNotFoundException
import org.teEcclesia.identity.repository.DeaconsSchoolLevelRepository
import org.teEcclesia.identity.repository.DeaconsSchoolYearRepository
import org.teEcclesia.materials.api.dto.request.AddLinkAttachmentRequest
import org.teEcclesia.materials.api.dto.request.CreateMaterialRequest
import org.teEcclesia.materials.api.dto.request.PublishMaterialRequest
import org.teEcclesia.materials.api.dto.request.ReorderAttachmentsRequest
import org.teEcclesia.materials.api.dto.request.ScheduleMaterialRequest
import org.teEcclesia.materials.api.dto.request.UpdateMaterialAttachmentTitleRequest
import org.teEcclesia.materials.api.dto.request.UpdateMaterialRequest
import org.teEcclesia.materials.api.dto.response.AdminMaterialResponse
import org.teEcclesia.materials.api.dto.response.MaterialAttachmentResponse
import org.teEcclesia.materials.api.dto.response.MaterialTargetYearResponse
import org.teEcclesia.materials.entity.Material
import org.teEcclesia.materials.entity.MaterialActivityLog
import org.teEcclesia.materials.entity.MaterialAttachment
import org.teEcclesia.materials.entity.enums.MaterialActivityAction
import org.teEcclesia.materials.entity.enums.MaterialAttachmentType
import org.teEcclesia.materials.entity.enums.MaterialLinkProvider
import org.teEcclesia.materials.entity.enums.MaterialStatus
import org.teEcclesia.materials.exception.MaterialAttachmentNotFoundException
import org.teEcclesia.materials.exception.MaterialNotFoundException
import org.teEcclesia.materials.exception.MaterialValidationException
import org.teEcclesia.materials.repository.MaterialActivityLogRepository
import org.teEcclesia.materials.repository.MaterialAttachmentInteractionRepository
import org.teEcclesia.materials.repository.MaterialAttachmentRepository
import org.teEcclesia.materials.repository.MaterialRepository
import org.teEcclesia.materials.repository.MaterialStudentStateRepository
import org.teEcclesia.storage.service.MaterialMediaCategory
import org.teEcclesia.storage.service.MaterialMediaStorageService
import java.net.URI
import java.time.Duration
import java.time.Instant
import java.util.Locale
import java.util.UUID

@Service
class MaterialAdminService(
    private val materialRepository: MaterialRepository,
    private val materialAttachmentRepository: MaterialAttachmentRepository,
    private val materialAttachmentInteractionRepository: MaterialAttachmentInteractionRepository,
    private val materialStudentStateRepository: MaterialStudentStateRepository,
    private val materialActivityLogRepository: MaterialActivityLogRepository,
    private val materialAuthorizationService: MaterialAuthorizationService,
    private val materialStorageQuotaService: MaterialStorageQuotaService,
    private val materialMediaStorageService: MaterialMediaStorageService,
    private val deaconsSchoolLevelRepository: DeaconsSchoolLevelRepository,
    private val deaconsSchoolYearRepository: DeaconsSchoolYearRepository,
    private val questionTopicRepository: QuestionTopicRepository,
    private val questionTopicLessonRepository: QuestionTopicLessonRepository,
    private val examRepository: ExamRepository,
    private val eventPublisher: TeEcclesiaEventPublisher,
    private val applicationEventPublisher: ApplicationEventPublisher
) {

    @Transactional
    fun createMaterial(callerId: UUID, request: CreateMaterialRequest): AdminMaterialResponse {
        materialAuthorizationService.requireLevelAccess(callerId, request.levelId)
        val level = deaconsSchoolLevelRepository.findById(request.levelId)
            .orElseThrow { ResourceNotFoundException("error.deacons_level_not_found") }

        val (topic, lesson, linkedExam) = resolveAssociations(
            levelId = request.levelId,
            topicId = request.topicId,
            lessonId = request.lessonId,
            linkedExamId = request.linkedExamId
        )
        val targetYears = resolveTargetYears(request.targetYearIds)
        val now = Instant.now()

        val saved = materialRepository.save(
            Material(
                title = request.title.trim(),
                description = request.description?.trim()?.takeIf { it.isNotEmpty() },
                level = level,
                topic = topic,
                lesson = lesson,
                linkedExam = linkedExam,
                targetYears = targetYears,
                status = MaterialStatus.DRAFT,
                pinnedByAdmin = request.pinnedByAdmin,
                createdBy = callerId,
                updatedBy = callerId,
                createdAt = now,
                updatedAt = now
            )
        )

        logActivity(saved, callerId, MaterialActivityAction.CREATED, null)
        return saved.toAdminResponse(emptyList(), materialMediaStorageService)
    }

    @Transactional
    fun updateMaterial(
        callerId: UUID,
        materialId: Long,
        request: UpdateMaterialRequest
    ): AdminMaterialResponse {
        materialAuthorizationService.requireMaterialAccess(callerId, materialId)
        val existing = materialRepository.findWithDetailsById(materialId)
            ?: throw MaterialNotFoundException()

        val (topic, lesson, linkedExam) = resolveAssociations(
            levelId = existing.level.id,
            topicId = request.topicId,
            lessonId = request.lessonId,
            linkedExamId = request.linkedExamId
        )
        val targetYears = resolveTargetYears(request.targetYearIds)

        val saved = materialRepository.save(
            existing.copy(
                title = request.title.trim(),
                description = request.description?.trim()?.takeIf { it.isNotEmpty() },
                topic = topic,
                lesson = lesson,
                linkedExam = linkedExam,
                targetYears = targetYears,
                pinnedByAdmin = request.pinnedByAdmin,
                updatedBy = callerId,
                updatedAt = Instant.now()
            )
        )

        logActivity(saved, callerId, MaterialActivityAction.UPDATED, null)
        val attachments = materialAttachmentRepository.findAllByMaterialIdOrderByDisplayOrderAscIdAsc(saved.id)
        return saved.toAdminResponse(attachments, materialMediaStorageService)
    }

    @Transactional(readOnly = true)
    fun getMaterialsPage(
        callerId: UUID,
        levelId: Long,
        status: MaterialStatus?,
        topicId: Long?,
        search: String?,
        pageable: Pageable
    ): Page<AdminMaterialResponse> {
        materialAuthorizationService.requireLevelAccess(callerId, levelId)
        val searchPattern = search?.trim()?.takeIf { it.isNotEmpty() }?.lowercase(Locale.ROOT)?.let { "%$it%" }
        val page = materialRepository.findAdminMaterialsPage(
            levelId = levelId,
            status = status,
            topicId = topicId,
            searchPattern = searchPattern,
            pageable = pageable
        )
        val materialIds = page.content.map { it.getId() }
        if (materialIds.isEmpty()) {
            return Page.empty(pageable)
        }
        val attachmentsByMaterialId = materialAttachmentRepository
            .findAllByMaterialIdInOrderByDisplayOrderAscIdAsc(materialIds)
            .groupBy { it.material.id }
        val targetYearsByMaterialId = materialRepository
            .findTargetYearsByMaterialIds(materialIds)
            .groupBy { it.getMaterialId() }

        return page.map { row ->
            AdminMaterialResponse(
                id = row.getId(),
                title = row.getTitle(),
                description = row.getDescription(),
                levelId = row.getLevelId(),
                levelName = row.getLevelName(),
                topicId = row.getTopicId(),
                topicName = row.getTopicName(),
                lessonId = row.getLessonId(),
                lessonName = row.getLessonName(),
                linkedExamId = row.getLinkedExamId(),
                linkedExamTitle = row.getLinkedExamTitle(),
                targetYears = targetYearsByMaterialId[row.getId()].orEmpty()
                    .map { MaterialTargetYearResponse(id = it.getYearId(), name = it.getYearName()) },
                status = row.getStatus(),
                pinnedByAdmin = row.getPinnedByAdmin(),
                scheduledPublishAt = row.getScheduledPublishAt(),
                publishedAt = row.getPublishedAt(),
                archivedAt = row.getArchivedAt(),
                notifyOnPublish = row.getNotifyOnPublish(),
                notificationSentAt = null,
                attachments = attachmentsByMaterialId[row.getId()].orEmpty()
                    .map { it.toResponse(materialMediaStorageService) },
                createdAt = row.getCreatedAt(),
                updatedAt = row.getUpdatedAt()
            )
        }
    }

    @Transactional(readOnly = true)
    fun getMaterialDetails(callerId: UUID, materialId: Long): AdminMaterialResponse {
        materialAuthorizationService.requireMaterialAccess(callerId, materialId)
        val material = materialRepository.findWithDetailsById(materialId)
            ?: throw MaterialNotFoundException()
        val attachments = materialAttachmentRepository.findAllByMaterialIdOrderByDisplayOrderAscIdAsc(materialId)
        return material.toAdminResponse(attachments, materialMediaStorageService)
    }

    @Transactional
    fun uploadAttachment(
        callerId: UUID,
        materialId: Long,
        attachmentType: MaterialAttachmentType,
        title: String,
        durationSeconds: Int?,
        file: MultipartFile
    ): MaterialAttachmentResponse {
        materialAuthorizationService.requireMaterialAccess(callerId, materialId)
        val material = materialRepository.findWithDetailsById(materialId)
            ?: throw MaterialNotFoundException()

        if (attachmentType == MaterialAttachmentType.LINK) {
            throw MaterialValidationException("error.materials.invalid_attachment_type")
        }
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) {
            throw MaterialValidationException("error.materials.attachment_title_required")
        }

        val currentCount = materialAttachmentRepository.countByMaterialId(materialId)
        if (currentCount >= MAX_ATTACHMENTS_PER_MATERIAL) {
            throw MaterialValidationException("error.materials.max_attachments_reached")
        }

        materialStorageQuotaService.assertCanUpload(file.size)

        val category = toMediaCategory(attachmentType)
        val stored = materialMediaStorageService.uploadMaterialMedia(
            file = file,
            category = category,
            folderName = "materials/${material.level.id}/$materialId",
            fileName = UUID.randomUUID().toString()
        )

        val saved = materialAttachmentRepository.save(
            MaterialAttachment(
                material = material,
                attachmentType = attachmentType,
                title = cleanTitle,
                displayOrder = currentCount.toInt(),
                storagePath = stored.relativePath,
                originalFileName = stored.fileName,
                mimeType = stored.mimeType,
                fileSizeBytes = stored.sizeBytes,
                durationSeconds = durationSeconds,
                uploadedBy = callerId,
                createdAt = Instant.now()
            )
        )

        logActivity(material, callerId, MaterialActivityAction.ATTACHMENT_ADDED, saved.title)
        return saved.toResponse(materialMediaStorageService)
    }

    @Transactional
    fun addLinkAttachment(
        callerId: UUID,
        materialId: Long,
        request: AddLinkAttachmentRequest
    ): MaterialAttachmentResponse {
        materialAuthorizationService.requireMaterialAccess(callerId, materialId)
        val material = materialRepository.findWithDetailsById(materialId)
            ?: throw MaterialNotFoundException()

        val currentCount = materialAttachmentRepository.countByMaterialId(materialId)
        if (currentCount >= MAX_ATTACHMENTS_PER_MATERIAL) {
            throw MaterialValidationException("error.materials.max_attachments_reached")
        }

        val cleanUrl = request.url.trim()
        if (!cleanUrl.startsWith("http://", ignoreCase = true) && !cleanUrl.startsWith("https://", ignoreCase = true)) {
            throw MaterialValidationException("error.materials.invalid_link_url")
        }

        val provider = detectLinkProvider(cleanUrl)
        val saved = materialAttachmentRepository.save(
            MaterialAttachment(
                material = material,
                attachmentType = MaterialAttachmentType.LINK,
                title = request.title.trim(),
                displayOrder = currentCount.toInt(),
                externalUrl = cleanUrl,
                linkProvider = provider,
                fileSizeBytes = 0L,
                uploadedBy = callerId,
                createdAt = Instant.now()
            )
        )

        logActivity(material, callerId, MaterialActivityAction.ATTACHMENT_ADDED, saved.title)
        return saved.toResponse(materialMediaStorageService)
    }

    @Transactional
    fun reorderAttachments(
        callerId: UUID,
        materialId: Long,
        request: ReorderAttachmentsRequest
    ): List<MaterialAttachmentResponse> {
        materialAuthorizationService.requireMaterialAccess(callerId, materialId)
        val existing = materialAttachmentRepository.findAllByMaterialIdOrderByDisplayOrderAscIdAsc(materialId)
        val existingIds = existing.map { it.id }.toSet()
        if (request.attachmentIds.toSet() != existingIds || request.attachmentIds.size != existing.size) {
            throw MaterialValidationException("error.materials.invalid_attachment_order")
        }

        val byId = existing.associateBy { it.id }
        val reordered = request.attachmentIds.mapIndexed { index, attachmentId ->
            val item = byId.getValue(attachmentId)
            item.copy(displayOrder = index)
        }
        val saved = materialAttachmentRepository.saveAll(reordered)
        return saved.sortedBy { it.displayOrder }.map { it.toResponse(materialMediaStorageService) }
    }

    @Transactional
    fun updateAttachmentTitle(
        callerId: UUID,
        materialId: Long,
        attachmentId: Long,
        request: UpdateMaterialAttachmentTitleRequest
    ): MaterialAttachmentResponse {
        materialAuthorizationService.requireMaterialAccess(callerId, materialId)
        val attachment = materialAttachmentRepository.findById(attachmentId)
            .orElseThrow { MaterialAttachmentNotFoundException() }
        if (attachment.material.id != materialId) {
            throw MaterialAttachmentNotFoundException()
        }
        val cleanTitle = request.title.trim()
        val saved = materialAttachmentRepository.save(attachment.copy(title = cleanTitle))
        logActivity(attachment.material, callerId, MaterialActivityAction.UPDATED, cleanTitle)
        return saved.toResponse(materialMediaStorageService)
    }

    @Transactional
    fun deleteAttachment(callerId: UUID, materialId: Long, attachmentId: Long) {
        materialAuthorizationService.requireMaterialAccess(callerId, materialId)
        val attachment = materialAttachmentRepository.findById(attachmentId)
            .orElseThrow { MaterialAttachmentNotFoundException() }
        if (attachment.material.id != materialId) {
            throw MaterialAttachmentNotFoundException()
        }
        val material = attachment.material
        val storagePath = attachment.storagePath
        val attachmentTitle = attachment.title

        logActivity(material, callerId, MaterialActivityAction.ATTACHMENT_REMOVED, attachmentTitle)
        materialAttachmentInteractionRepository.deleteAllByAttachmentId(attachmentId)
        materialAttachmentRepository.deleteById(attachmentId)
        materialAttachmentRepository.flush()

        if (!storagePath.isNullOrBlank()) {
            deleteFromR2AfterCommit(listOf(storagePath))
        }
    }

    @Transactional
    fun deleteMaterial(callerId: UUID, materialId: Long) {
        materialAuthorizationService.requireMaterialAccess(callerId, materialId)
        val material = materialRepository.findWithDetailsById(materialId)
            ?: throw MaterialNotFoundException()

        val pathsToDelete = materialAttachmentRepository
            .findAllByMaterialIdOrderByDisplayOrderAscIdAsc(materialId)
            .mapNotNull { it.storagePath?.takeIf { p -> p.isNotBlank() } }

        logActivity(material, callerId, MaterialActivityAction.DELETED, null)
        materialAttachmentInteractionRepository.deleteAllByMaterialId(materialId)
        materialStudentStateRepository.deleteAllByMaterialId(materialId)
        val managedAttachments = materialAttachmentRepository.findAllByMaterialIdOrderByDisplayOrderAscIdAsc(materialId)
        if (managedAttachments.isNotEmpty()) {
            materialAttachmentRepository.deleteAll(managedAttachments)
            materialAttachmentRepository.flush()
        }
        materialRepository.deleteById(materialId)
        materialRepository.flush()

        if (material.status == MaterialStatus.SCHEDULED) {
            applicationEventPublisher.publishEvent(MaterialScheduleChangedEvent)
        }

        if (pathsToDelete.isNotEmpty()) {
            deleteFromR2AfterCommit(pathsToDelete)
        }
    }

    @Transactional
    fun publishMaterial(
        callerId: UUID,
        materialId: Long,
        request: PublishMaterialRequest
    ): AdminMaterialResponse {
        materialAuthorizationService.requireMaterialAccess(callerId, materialId)
        val material = materialRepository.findWithDetailsById(materialId)
            ?: throw MaterialNotFoundException()

        val now = Instant.now()
        var updated = materialRepository.save(
            material.copy(
                status = MaterialStatus.PUBLISHED,
                publishedAt = material.publishedAt ?: now,
                scheduledPublishAt = null,
                archivedAt = null,
                archivedBy = null,
                notifyOnPublish = request.notifyStudents,
                updatedBy = callerId,
                updatedAt = now
            )
        )

        if (request.notifyStudents && updated.notificationSentAt == null) {
            updated = sendPublishedNotification(updated, now)
        }

        logActivity(updated, callerId, MaterialActivityAction.PUBLISHED, null)
        if (material.status == MaterialStatus.SCHEDULED) {
            applicationEventPublisher.publishEvent(MaterialScheduleChangedEvent)
        }
        val attachments = materialAttachmentRepository.findAllByMaterialIdOrderByDisplayOrderAscIdAsc(materialId)
        return updated.toAdminResponse(attachments, materialMediaStorageService)
    }

    @Transactional
    fun notifyPublishedMaterial(callerId: UUID, materialId: Long): AdminMaterialResponse {
        materialAuthorizationService.requireMaterialAccess(callerId, materialId)
        val material = materialRepository.findWithDetailsById(materialId)
            ?: throw MaterialNotFoundException()
        if (material.status != MaterialStatus.PUBLISHED) {
            throw MaterialValidationException("error.materials.notify_requires_published")
        }
        val now = Instant.now()
        val lastSent = material.notificationSentAt
        if (lastSent != null && Duration.between(lastSent, now) < Duration.ofMinutes(NOTIFY_COOLDOWN_MINUTES)) {
            throw MaterialValidationException("error.materials.notify_cooldown")
        }
        val updated = sendPublishedNotification(material.copy(notifyOnPublish = true), now)
        logActivity(updated, callerId, MaterialActivityAction.PUBLISHED, "Re-notified students")
        val attachments = materialAttachmentRepository.findAllByMaterialIdOrderByDisplayOrderAscIdAsc(materialId)
        return updated.toAdminResponse(attachments, materialMediaStorageService)
    }

    @Transactional
    fun scheduleMaterial(
        callerId: UUID,
        materialId: Long,
        request: ScheduleMaterialRequest
    ): AdminMaterialResponse {
        materialAuthorizationService.requireMaterialAccess(callerId, materialId)
        val material = materialRepository.findWithDetailsById(materialId)
            ?: throw MaterialNotFoundException()

        val now = Instant.now()
        if (!request.scheduledPublishAt.isAfter(now)) {
            throw MaterialValidationException("error.materials.schedule_must_be_future")
        }

        val updated = materialRepository.save(
            material.copy(
                status = MaterialStatus.SCHEDULED,
                scheduledPublishAt = request.scheduledPublishAt,
                notifyOnPublish = request.notifyOnPublish,
                archivedAt = null,
                archivedBy = null,
                updatedBy = callerId,
                updatedAt = now
            )
        )

        logActivity(updated, callerId, MaterialActivityAction.SCHEDULED, request.scheduledPublishAt.toString())
        applicationEventPublisher.publishEvent(MaterialScheduleChangedEvent)
        val attachments = materialAttachmentRepository.findAllByMaterialIdOrderByDisplayOrderAscIdAsc(materialId)
        return updated.toAdminResponse(attachments, materialMediaStorageService)
    }

    @Transactional
    fun unpublishMaterial(callerId: UUID, materialId: Long): AdminMaterialResponse {
        materialAuthorizationService.requireMaterialAccess(callerId, materialId)
        val material = materialRepository.findWithDetailsById(materialId)
            ?: throw MaterialNotFoundException()

        val updated = materialRepository.save(
            material.copy(
                status = MaterialStatus.DRAFT,
                scheduledPublishAt = null,
                updatedBy = callerId,
                updatedAt = Instant.now()
            )
        )

        logActivity(updated, callerId, MaterialActivityAction.UNPUBLISHED, null)
        if (material.status == MaterialStatus.SCHEDULED) {
            applicationEventPublisher.publishEvent(MaterialScheduleChangedEvent)
        }
        val attachments = materialAttachmentRepository.findAllByMaterialIdOrderByDisplayOrderAscIdAsc(materialId)
        return updated.toAdminResponse(attachments, materialMediaStorageService)
    }

    @Transactional
    fun archiveMaterial(callerId: UUID, materialId: Long): AdminMaterialResponse {
        materialAuthorizationService.requireMaterialAccess(callerId, materialId)
        val material = materialRepository.findWithDetailsById(materialId)
            ?: throw MaterialNotFoundException()

        val now = Instant.now()
        val updated = materialRepository.save(
            material.copy(
                status = MaterialStatus.ARCHIVED,
                archivedAt = now,
                archivedBy = callerId,
                updatedBy = callerId,
                updatedAt = now
            )
        )

        logActivity(updated, callerId, MaterialActivityAction.ARCHIVED, null)
        if (material.status == MaterialStatus.SCHEDULED) {
            applicationEventPublisher.publishEvent(MaterialScheduleChangedEvent)
        }
        val attachments = materialAttachmentRepository.findAllByMaterialIdOrderByDisplayOrderAscIdAsc(materialId)
        return updated.toAdminResponse(attachments, materialMediaStorageService)
    }

    @Transactional
    fun unarchiveMaterial(callerId: UUID, materialId: Long): AdminMaterialResponse {
        materialAuthorizationService.requireMaterialAccess(callerId, materialId)
        val material = materialRepository.findWithDetailsById(materialId)
            ?: throw MaterialNotFoundException()

        val nextStatus = if (material.publishedAt != null) MaterialStatus.PUBLISHED else MaterialStatus.DRAFT
        val updated = materialRepository.save(
            material.copy(
                status = nextStatus,
                archivedAt = null,
                archivedBy = null,
                updatedBy = callerId,
                updatedAt = Instant.now()
            )
        )

        logActivity(updated, callerId, MaterialActivityAction.UNARCHIVED, null)
        val attachments = materialAttachmentRepository.findAllByMaterialIdOrderByDisplayOrderAscIdAsc(materialId)
        return updated.toAdminResponse(attachments, materialMediaStorageService)
    }

    @Transactional
    fun toggleAdminPin(callerId: UUID, materialId: Long): AdminMaterialResponse {
        materialAuthorizationService.requireMaterialAccess(callerId, materialId)
        val material = materialRepository.findWithDetailsById(materialId)
            ?: throw MaterialNotFoundException()

        val nextPinned = !material.pinnedByAdmin
        val updated = materialRepository.save(
            material.copy(
                pinnedByAdmin = nextPinned,
                updatedBy = callerId,
                updatedAt = Instant.now()
            )
        )

        val action = if (nextPinned) MaterialActivityAction.PINNED else MaterialActivityAction.UNPINNED
        logActivity(updated, callerId, action, null)
        val attachments = materialAttachmentRepository.findAllByMaterialIdOrderByDisplayOrderAscIdAsc(materialId)
        return updated.toAdminResponse(attachments, materialMediaStorageService)
    }

    fun sendPublishedNotification(material: Material, now: Instant): Material {
        val targetYearIds = material.targetYears.map { it.id }
        val hasTargetYears = targetYearIds.isNotEmpty()
        val effectiveYearIds = if (hasTargetYears) targetYearIds else listOf(-1L)

        val studentIds = materialRepository.findEligibleStudentIds(
            levelId = material.level.id,
            hasTargetYears = hasTargetYears,
            targetYearIds = effectiveYearIds,
            approvedStatus = UserStatus.APPROVED,
            studentRole = UserRole.MAKHDOOM
        )

        if (studentIds.isNotEmpty()) {
            val dataPayload = mapOf(
                "action" to "MATERIAL_PUBLISHED",
                "materialId" to material.id.toString(),
                "materialTitle" to material.title
            )
            val notifications = studentIds.map { studentId ->
                NotificationDetails(
                    userId = studentId,
                    subject = "مادة دراسية جديدة",
                    message = "تم نشر مادة جديدة: \"${material.title}\"",
                    type = NotificationType.SYSTEM,
                    medium = NotificationMedium.PUSH,
                    dataPayload = dataPayload
                )
            }
            eventPublisher.publish(UserNotificationsEvent(notifications))
        }

        return materialRepository.save(material.copy(notificationSentAt = now))
    }

    private fun resolveAssociations(
        levelId: Long,
        topicId: Long?,
        lessonId: Long?,
        linkedExamId: Long?
    ): Triple<QuestionTopic?, QuestionTopicLesson?, Exam?> {
        val topic = topicId?.let { id ->
            val found = questionTopicRepository.findById(id)
                .orElseThrow { QuestionTopicNotFoundException() }
            if (found.level.id != levelId) {
                throw MaterialValidationException("error.materials.topic_level_mismatch")
            }
            found
        }
        val lesson = lessonId?.let { id ->
            val found = questionTopicLessonRepository.findById(id)
                .orElseThrow { QuestionTopicLessonNotFoundException() }
            if (topic != null && found.topic.id != topic.id) {
                throw MaterialValidationException("error.materials.lesson_topic_mismatch")
            }
            if (found.topic.level.id != levelId) {
                throw MaterialValidationException("error.materials.topic_level_mismatch")
            }
            found
        }
        val linkedExam = linkedExamId?.let { id ->
            val found = examRepository.findById(id)
                .orElseThrow { ExamNotFoundException() }
            if (found.level.id != levelId) {
                throw MaterialValidationException("error.materials.exam_level_mismatch")
            }
            found
        }
        return Triple(topic, lesson, linkedExam)
    }

    private fun resolveTargetYears(yearIds: List<Long>): Set<DeaconsSchoolYear> {
        val distinctIds = yearIds.distinct()
        if (distinctIds.isEmpty()) {
            return emptySet()
        }
        val found = deaconsSchoolYearRepository.findAllById(distinctIds)
        if (found.size != distinctIds.size) {
            throw ResourceNotFoundException("error.deacons_year_not_found")
        }
        return found.toSet()
    }

    private fun toMediaCategory(type: MaterialAttachmentType): MaterialMediaCategory {
        return when (type) {
            MaterialAttachmentType.IMAGE -> MaterialMediaCategory.IMAGE
            MaterialAttachmentType.AUDIO -> MaterialMediaCategory.AUDIO
            MaterialAttachmentType.PDF -> MaterialMediaCategory.PDF
            MaterialAttachmentType.DOCUMENT -> MaterialMediaCategory.DOCUMENT
            MaterialAttachmentType.VIDEO -> MaterialMediaCategory.VIDEO
            MaterialAttachmentType.LINK -> throw MaterialValidationException("error.materials.invalid_attachment_type")
        }
    }

    private fun detectLinkProvider(url: String): MaterialLinkProvider {
        val host = try {
            URI(url).host?.lowercase(Locale.ROOT).orEmpty()
        } catch (_: Exception) {
            ""
        }
        return when {
            host.contains("youtube.com") || host.contains("youtu.be") -> MaterialLinkProvider.YOUTUBE
            host.contains("drive.google.com") || host.contains("docs.google.com") -> MaterialLinkProvider.GOOGLE_DRIVE
            host.contains("soundcloud.com") -> MaterialLinkProvider.SOUNDCLOUD
            host == "t.me" || host.endsWith(".t.me") || host.contains("telegram.me") -> MaterialLinkProvider.TELEGRAM
            else -> MaterialLinkProvider.GENERIC
        }
    }

    private fun logActivity(
        material: Material,
        actorUserId: UUID,
        action: MaterialActivityAction,
        details: String?
    ) {
        materialActivityLogRepository.save(
            MaterialActivityLog(
                materialIdSnapshot = material.id,
                materialTitleSnapshot = material.title,
                levelId = material.level.id,
                actorUserId = actorUserId,
                action = action,
                details = details,
                createdAt = Instant.now()
            )
        )
    }

    private fun deleteFromR2AfterCommit(paths: List<String>) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(object : TransactionSynchronization {
                override fun afterCommit() {
                    paths.forEach { materialMediaStorageService.deleteObject(it) }
                }
            })
        } else {
            paths.forEach { materialMediaStorageService.deleteObject(it) }
        }
    }

    private companion object {
        const val MAX_ATTACHMENTS_PER_MATERIAL = 10L
        const val NOTIFY_COOLDOWN_MINUTES = 10L
    }
}
