package org.teEcclesia.materials.service

import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.teEcclesia.exams.api.dto.response.QuestionTopicLessonResponse
import org.teEcclesia.exams.api.dto.response.QuestionTopicResponse
import org.teEcclesia.exams.entity.Exam
import org.teEcclesia.exams.entity.enums.ExamAttemptStatus
import org.teEcclesia.exams.entity.enums.ExamType
import org.teEcclesia.exams.entity.enums.ResultVisibilityMode
import org.teEcclesia.exams.entity.enums.StudentExamStatus
import org.teEcclesia.exams.entity.enums.SubmissionGradingStatus
import org.teEcclesia.exams.repository.ExamAttemptRepository
import org.teEcclesia.exams.repository.ExamBlockedUserRepository
import org.teEcclesia.exams.repository.QuestionTopicLessonRepository
import org.teEcclesia.exams.repository.QuestionTopicRepository
import org.teEcclesia.identity.entity.enums.UserRole
import org.teEcclesia.identity.exception.UnauthorizedException
import org.teEcclesia.identity.repository.UserRepository
import org.teEcclesia.materials.api.dto.request.OfflineSyncRequest
import org.teEcclesia.materials.api.dto.request.RecordMaterialInteractionRequest
import org.teEcclesia.materials.api.dto.response.LinkedExamInfoResponse
import org.teEcclesia.materials.api.dto.response.MaterialTargetYearResponse
import org.teEcclesia.materials.api.dto.response.MaterialToggleResponse
import org.teEcclesia.materials.api.dto.response.OfflineSyncResponse
import org.teEcclesia.materials.api.dto.response.StudentMaterialDetailsResponse
import org.teEcclesia.materials.api.dto.response.StudentMaterialProgressResponse
import org.teEcclesia.materials.api.dto.response.StudentMaterialSummaryResponse
import org.teEcclesia.materials.api.dto.response.TopicProgressResponse
import org.teEcclesia.materials.entity.Material
import org.teEcclesia.materials.entity.MaterialAttachmentInteraction
import org.teEcclesia.materials.entity.MaterialStudentState
import org.teEcclesia.materials.entity.enums.MaterialAttachmentType
import org.teEcclesia.materials.entity.enums.MaterialInteractionType
import org.teEcclesia.materials.entity.enums.MaterialStatus
import org.teEcclesia.materials.exception.MaterialAttachmentNotFoundException
import org.teEcclesia.materials.exception.MaterialNotFoundException
import org.teEcclesia.materials.exception.MaterialValidationException
import org.teEcclesia.materials.repository.MaterialAttachmentInteractionRepository
import org.teEcclesia.materials.repository.MaterialAttachmentRepository
import org.teEcclesia.materials.repository.MaterialRepository
import org.teEcclesia.materials.repository.MaterialStudentStateRepository
import org.teEcclesia.storage.service.MaterialMediaStorageService
import java.time.Instant
import java.util.Locale
import java.util.UUID
import kotlin.math.round

@Service
class MaterialStudentService(
    private val materialRepository: MaterialRepository,
    private val materialAttachmentRepository: MaterialAttachmentRepository,
    private val materialStudentStateRepository: MaterialStudentStateRepository,
    private val materialAttachmentInteractionRepository: MaterialAttachmentInteractionRepository,
    private val materialAuthorizationService: MaterialAuthorizationService,
    private val materialMediaStorageService: MaterialMediaStorageService,
    private val questionTopicRepository: QuestionTopicRepository,
    private val questionTopicLessonRepository: QuestionTopicLessonRepository,
    private val examAttemptRepository: ExamAttemptRepository,
    private val examBlockedUserRepository: ExamBlockedUserRepository,
    private val userRepository: UserRepository
) {

    @Transactional(readOnly = true)
    fun getTopicsForReader(callerId: UUID, levelId: Long?): List<QuestionTopicResponse> {
        val scope = materialAuthorizationService.resolveReadableScope(callerId, levelId)
        val targetLevelId = levelId ?: scope.levelIds.firstOrNull() ?: return emptyList()
        val topics = questionTopicRepository.findByLevelIdOrderByNameAsc(targetLevelId)
        val topicIds = topics.map { it.id }
        val lessonsByTopicId = if (topicIds.isEmpty()) {
            emptyMap()
        } else {
            questionTopicLessonRepository.findByTopicIdInOrderByTopicIdAscLessonNumberAsc(topicIds)
                .groupBy { it.topic.id }
        }
        return topics.map { topic ->
            QuestionTopicResponse(
                id = topic.id,
                levelId = targetLevelId,
                name = topic.name,
                lessons = lessonsByTopicId[topic.id].orEmpty().map { lesson ->
                    QuestionTopicLessonResponse(
                        id = lesson.id,
                        topicId = topic.id,
                        lessonNumber = lesson.lessonNumber,
                        title = lesson.title
                    )
                }
            )
        }
    }

    @Transactional(readOnly = true)
    fun getMaterialsPage(
        callerId: UUID,
        levelId: Long?,
        topicId: Long?,
        lessonId: Long?,
        attachmentType: MaterialAttachmentType?,
        bookmarkedOnly: Boolean,
        studied: Boolean?,
        search: String?,
        pageable: Pageable
    ): Page<StudentMaterialSummaryResponse> {
        val scope = materialAuthorizationService.resolveReadableScope(callerId, levelId)
        if (scope.levelIds.isEmpty()) {
            return Page.empty(pageable)
        }
        val searchPattern = search?.trim()?.takeIf { it.isNotEmpty() }?.lowercase(Locale.ROOT)?.let { "%$it%" }
        val page = materialRepository.findPublishedForStudentPage(
            userId = callerId,
            levelIds = scope.levelIds,
            publishedStatus = MaterialStatus.PUBLISHED,
            yearId = scope.yearId,
            topicId = topicId,
            lessonId = lessonId,
            attachmentType = attachmentType,
            bookmarkedOnly = bookmarkedOnly,
            studiedFilter = studied,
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

        return page.map { row ->
            StudentMaterialSummaryResponse(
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
                pinnedByAdmin = row.getPinnedByAdmin(),
                publishedAt = row.getPublishedAt(),
                studied = row.getStudiedAt() != null,
                bookmarked = row.getBookmarkedAt() != null,
                openCount = row.getOpenCount() ?: 0,
                attachments = attachmentsByMaterialId[row.getId()].orEmpty()
                    .map { it.toResponse(materialMediaStorageService) }
            )
        }
    }

    @Transactional(readOnly = true)
    fun getMaterialDetails(callerId: UUID, materialId: Long): StudentMaterialDetailsResponse {
        val material = requireReadablePublishedMaterial(callerId, materialId)
        val attachments = materialAttachmentRepository.findAllByMaterialIdOrderByDisplayOrderAscIdAsc(materialId)
        val state = materialStudentStateRepository.findByMaterialIdAndUserId(materialId, callerId)

        return StudentMaterialDetailsResponse(
            id = material.id,
            title = material.title,
            description = material.description,
            levelId = material.level.id,
            levelName = material.level.name,
            topicId = material.topic?.id,
            topicName = material.topic?.name,
            lessonId = material.lesson?.id,
            lessonName = material.lesson?.title,
            linkedExamId = material.linkedExam?.id,
            linkedExamTitle = material.linkedExam?.title,
            targetYears = material.targetYears.sortedBy { it.name }
                .map { MaterialTargetYearResponse(id = it.id, name = it.name) },
            pinnedByAdmin = material.pinnedByAdmin,
            publishedAt = material.publishedAt,
            studied = state?.studiedAt != null,
            studiedAt = state?.studiedAt,
            bookmarked = state?.bookmarkedAt != null,
            bookmarkedAt = state?.bookmarkedAt,
            openCount = state?.openCount ?: 0,
            attachments = attachments.map { it.toResponse(materialMediaStorageService) },
            linkedExam = material.linkedExam?.let { resolveLinkedExamInfo(callerId, it) }
        )
    }

    private fun resolveLinkedExamInfo(callerId: UUID, exam: Exam): LinkedExamInfoResponse {
        val role = userRepository.findRoleById(callerId)
        if (role != UserRole.MAKHDOOM) {
            return LinkedExamInfoResponse(
                id = exam.id,
                title = exam.title,
                examType = exam.examType,
                status = null,
                hasInProgressAttempt = false,
                canViewDetailedReview = false,
                startAt = exam.startAt,
                endAt = exam.endAt,
                totalScore = exam.totalScore,
                studentScore = null
            )
        }

        val now = Instant.now()
        val attempt = examAttemptRepository.findActiveByUserIdAndExamIdIn(callerId, listOf(exam.id)).firstOrNull()
        val isSubmitted = attempt?.attemptStatus == ExamAttemptStatus.SUBMITTED && attempt.absentMarkedAt == null
        val isInProgress = attempt?.attemptStatus == ExamAttemptStatus.IN_PROGRESS
        val isBlocked = !isSubmitted &&
            examBlockedUserRepository.findBlockedExamIdsByExamIdInAndUserId(listOf(exam.id), callerId).contains(exam.id)

        val effectiveEndAt = if (isInProgress && attempt != null) {
            val durationLimit = exam.durationMinutes?.let { attempt.startedAt.plusSeconds(it.toLong() * 60L) }
            if (durationLimit != null && durationLimit.isBefore(exam.endAt)) durationLimit else exam.endAt
        } else {
            null
        }

        val status = if (exam.examType == ExamType.DIRECT_GRADE) {
            if (isSubmitted) StudentExamStatus.SUBMITTED else StudentExamStatus.MISSED
        } else {
            when {
                isSubmitted -> StudentExamStatus.SUBMITTED
                isBlocked -> StudentExamStatus.BLOCKED
                now.isBefore(exam.startAt) -> StudentExamStatus.UPCOMING
                effectiveEndAt != null && !now.isAfter(effectiveEndAt) -> StudentExamStatus.ACTIVE
                effectiveEndAt != null && now.isAfter(effectiveEndAt) -> StudentExamStatus.MISSED
                now.isAfter(exam.endAt) -> StudentExamStatus.MISSED
                else -> StudentExamStatus.ACTIVE
            }
        }

        val resultsPublished = exam.resultsPublishedAt != null
        val gradingComplete = isSubmitted &&
            attempt?.totalScore != null &&
            (attempt.gradingStatus == SubmissionGradingStatus.AUTO_GRADED ||
                attempt.gradingStatus == SubmissionGradingStatus.FULLY_GRADED)
        val canViewDetailedReview = resultsPublished &&
            gradingComplete &&
            exam.resultVisibilityMode == ResultVisibilityMode.QUESTIONS_AND_FEEDBACK

        return LinkedExamInfoResponse(
            id = exam.id,
            title = exam.title,
            examType = exam.examType,
            status = status,
            hasInProgressAttempt = status == StudentExamStatus.ACTIVE && isInProgress,
            canViewDetailedReview = canViewDetailedReview,
            startAt = exam.startAt,
            endAt = exam.endAt,
            totalScore = exam.totalScore,
            studentScore = if (resultsPublished && gradingComplete) attempt?.totalScore else null
        )
    }

    @Transactional
    fun recordInteraction(
        callerId: UUID,
        materialId: Long,
        request: RecordMaterialInteractionRequest
    ) {
        val material = requireReadablePublishedMaterial(callerId, materialId)
        val now = Instant.now()
        val existingState = materialStudentStateRepository.findByMaterialIdAndUserId(materialId, callerId)
            ?: MaterialStudentState(material = material, userId = callerId)

        val updatedState = when (request.interactionType) {
            MaterialInteractionType.OPEN_MATERIAL -> existingState.copy(
                firstOpenedAt = existingState.firstOpenedAt ?: now,
                lastOpenedAt = now,
                openCount = existingState.openCount + 1
            )
            MaterialInteractionType.OPEN_ATTACHMENT -> existingState.copy(
                firstOpenedAt = existingState.firstOpenedAt ?: now,
                lastOpenedAt = now,
                openCount = existingState.openCount + 1
            )
            MaterialInteractionType.DOWNLOAD_ATTACHMENT -> existingState.copy(
                firstOpenedAt = existingState.firstOpenedAt ?: now,
                lastOpenedAt = now,
                downloadCount = existingState.downloadCount + 1
            )
            MaterialInteractionType.CLICK_LINK -> existingState.copy(
                firstOpenedAt = existingState.firstOpenedAt ?: now,
                lastOpenedAt = now,
                linkClickCount = existingState.linkClickCount + 1
            )
        }
        materialStudentStateRepository.save(updatedState)

        if (request.interactionType != MaterialInteractionType.OPEN_MATERIAL) {
            val attachmentId = request.attachmentId
                ?: throw MaterialValidationException("error.materials.attachment_id_required")
            val attachment = materialAttachmentRepository.findById(attachmentId)
                .orElseThrow { MaterialAttachmentNotFoundException() }
            if (attachment.material.id != materialId) {
                throw MaterialAttachmentNotFoundException()
            }

            val existingInteraction = materialAttachmentInteractionRepository
                .findByAttachmentIdAndUserId(attachmentId, callerId)
            val baseInteraction = existingInteraction ?: MaterialAttachmentInteraction(
                attachment = attachment,
                material = material,
                userId = callerId,
                firstInteractedAt = now,
                lastInteractedAt = now
            )

            val updatedInteraction = when (request.interactionType) {
                MaterialInteractionType.OPEN_ATTACHMENT,
                MaterialInteractionType.CLICK_LINK -> baseInteraction.copy(
                    openCount = baseInteraction.openCount + 1,
                    lastInteractedAt = now
                )
                MaterialInteractionType.DOWNLOAD_ATTACHMENT -> baseInteraction.copy(
                    downloadCount = baseInteraction.downloadCount + 1,
                    lastInteractedAt = now
                )
                MaterialInteractionType.OPEN_MATERIAL -> baseInteraction
            }
            materialAttachmentInteractionRepository.save(updatedInteraction)
        }
    }

    @Transactional
    fun toggleStudied(callerId: UUID, materialId: Long): MaterialToggleResponse {
        val material = requireReadablePublishedMaterial(callerId, materialId)
        val now = Instant.now()
        val existing = materialStudentStateRepository.findByMaterialIdAndUserId(materialId, callerId)
            ?: MaterialStudentState(material = material, userId = callerId)
        val nextStudiedAt = if (existing.studiedAt != null) null else now
        val saved = materialStudentStateRepository.save(existing.copy(studiedAt = nextStudiedAt))
        return MaterialToggleResponse(
            materialId = materialId,
            studied = saved.studiedAt != null,
            bookmarked = saved.bookmarkedAt != null,
            studiedAt = saved.studiedAt,
            bookmarkedAt = saved.bookmarkedAt
        )
    }

    @Transactional
    fun toggleBookmark(callerId: UUID, materialId: Long): MaterialToggleResponse {
        val material = requireReadablePublishedMaterial(callerId, materialId)
        val now = Instant.now()
        val existing = materialStudentStateRepository.findByMaterialIdAndUserId(materialId, callerId)
            ?: MaterialStudentState(material = material, userId = callerId)
        val nextBookmarkedAt = if (existing.bookmarkedAt != null) null else now
        val saved = materialStudentStateRepository.save(existing.copy(bookmarkedAt = nextBookmarkedAt))
        return MaterialToggleResponse(
            materialId = materialId,
            studied = saved.studiedAt != null,
            bookmarked = saved.bookmarkedAt != null,
            studiedAt = saved.studiedAt,
            bookmarkedAt = saved.bookmarkedAt
        )
    }

    @Transactional(readOnly = true)
    fun getMyProgress(callerId: UUID, levelId: Long?): StudentMaterialProgressResponse {
        val scope = materialAuthorizationService.resolveReadableScope(callerId, levelId)
        if (scope.levelIds.isEmpty()) {
            return StudentMaterialProgressResponse(
                totalMaterials = 0,
                studiedMaterials = 0,
                progressPercent = 0.0,
                topics = emptyList()
            )
        }
        val rows = materialRepository.findStudentProgressStats(
            userId = callerId,
            levelIds = scope.levelIds,
            publishedStatus = MaterialStatus.PUBLISHED,
            yearId = scope.yearId
        )
        val total = rows.size
        val studied = rows.count { it.getStudiedAt() != null }
        val overallPercent = calculatePercent(studied.toLong(), total.toLong())

        val topics = rows
            .groupBy { it.getTopicId() }
            .map { (topicId, topicRows) ->
                val topicTotal = topicRows.size
                val topicStudied = topicRows.count { it.getStudiedAt() != null }
                TopicProgressResponse(
                    topicId = topicId,
                    topicName = topicRows.firstOrNull()?.getTopicName(),
                    totalCount = topicTotal,
                    studiedCount = topicStudied,
                    progressPercent = calculatePercent(topicStudied.toLong(), topicTotal.toLong())
                )
            }
            .sortedWith(compareBy<TopicProgressResponse> { it.topicId == null }.thenBy { it.topicName })

        return StudentMaterialProgressResponse(
            totalMaterials = total,
            studiedMaterials = studied,
            progressPercent = overallPercent,
            topics = topics
        )
    }

    @Transactional(readOnly = true)
    fun offlineSync(callerId: UUID, request: OfflineSyncRequest): OfflineSyncResponse {
        val distinctMaterialIds = request.materialIds.distinct()
        val removedMaterialIds = if (distinctMaterialIds.isEmpty()) {
            emptyList()
        } else {
            val activeMaterialIds = materialRepository
                .findActivePublishedMaterialIds(distinctMaterialIds, MaterialStatus.PUBLISHED)
                .toSet()
            distinctMaterialIds.filterNot { it in activeMaterialIds }
        }

        val distinctAttachmentIds = request.attachmentIds.distinct()
        val removedAttachmentIds = if (distinctAttachmentIds.isEmpty()) {
            emptyList()
        } else {
            val activeAttachmentIds = materialAttachmentRepository
                .findActivePublishedAttachmentIds(distinctAttachmentIds, MaterialStatus.PUBLISHED)
                .toSet()
            distinctAttachmentIds.filterNot { it in activeAttachmentIds }
        }

        return OfflineSyncResponse(
            removedMaterialIds = removedMaterialIds,
            removedAttachmentIds = removedAttachmentIds
        )
    }

    private fun requireReadablePublishedMaterial(callerId: UUID, materialId: Long): Material {
        val material = materialRepository.findWithDetailsById(materialId)
            ?: throw MaterialNotFoundException()
        if (material.status != MaterialStatus.PUBLISHED) {
            throw MaterialNotFoundException()
        }
        val scope = materialAuthorizationService.resolveReadableScope(callerId, material.level.id)
        if (scope.yearId != null && material.targetYears.isNotEmpty() &&
            material.targetYears.none { it.id == scope.yearId }
        ) {
            throw UnauthorizedException("error.materials.access_denied")
        }
        return material
    }

    private fun calculatePercent(part: Long, total: Long): Double {
        if (total <= 0L) return 0.0
        return round((part.toDouble() / total.toDouble()) * 10000.0) / 100.0
    }
}
