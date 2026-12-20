package org.teEcclesia.identity.service

import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.i18n.LocaleContextHolder
import org.springframework.data.domain.Page
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Pageable
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import org.teEcclesia.identity.api.dto.request.AdminSendNotificationRequest
import org.teEcclesia.identity.api.dto.request.ScheduledNotificationRequest
import org.teEcclesia.identity.api.dto.response.ScheduledNotificationDetailResponse
import org.teEcclesia.identity.api.dto.response.ScheduledNotificationSummaryResponse
import org.teEcclesia.identity.api.dto.response.resolveUrl
import org.teEcclesia.identity.attendance.dto.AttendeeUserPreviewResponse
import org.teEcclesia.identity.entity.ScheduledNotification
import org.teEcclesia.identity.entity.enums.NotificationRecurrenceType
import org.teEcclesia.identity.entity.enums.UserRole
import org.teEcclesia.identity.exception.ResourceNotFoundException
import org.teEcclesia.identity.repository.EducationalStageRepository
import org.teEcclesia.identity.repository.ScheduledNotificationRepository
import java.time.Instant
import java.util.UUID

@Service
class ScheduledNotificationService(
    private val scheduledNotificationRepository: ScheduledNotificationRepository,
    private val educationalStageRepository: EducationalStageRepository,
    private val adminNotificationService: AdminNotificationService,
    private val recurrenceCalculator: RecurrenceCalculator,
    private val applicationEventPublisher: ApplicationEventPublisher,
    platformTransactionManager: PlatformTransactionManager,
    @param:Value("\${storage.teEcclesia.cdn-endpoint}") private val cdnEndpoint: String,
    @param:Value("\${identity.resources.profile-image-directory}") private val profileImageDirectory: String
) {
    private val log = LoggerFactory.getLogger(ScheduledNotificationService::class.java)
    private val transactionTemplate = TransactionTemplate(platformTransactionManager)
    private val imagesBaseUrl = "$cdnEndpoint/$profileImageDirectory"

    @Transactional(readOnly = true)
    fun list(pageable: Pageable): Page<ScheduledNotificationSummaryResponse> {
        val page = scheduledNotificationRepository.findAllByOrderByCreatedAtDesc(pageable)
        if (page.isEmpty) {
            return page.map { throw IllegalStateException() }
        }

        val ids = page.content.map { it.id }
        val userCountsById = scheduledNotificationRepository.findTargetUserCountsByIds(ids)
            .associate { it.getId() to it.getUserCount() }

        val stageIds = page.content.mapNotNull { it.educationalStageId }.distinct()
        val stagesById = if (stageIds.isEmpty()) {
            emptyMap()
        } else {
            educationalStageRepository.findAllById(stageIds).associateBy { it.id }
        }

        val isEn = LocaleContextHolder.getLocale().language.startsWith("en", ignoreCase = true)

        return page.map { sn ->
            val stageName = sn.educationalStageId?.let { id ->
                stagesById[id]?.let { stage -> if (isEn) stage.nameEn else stage.nameAr }
            }
            toSummaryResponse(
                entity = sn,
                educationalStageName = stageName,
                targetUserCount = userCountsById[sn.id] ?: 0
            )
        }
    }

    @Transactional(readOnly = true)
    fun getById(id: Long): ScheduledNotificationDetailResponse {
        val entity = scheduledNotificationRepository.findByIdOrNull(id)
            ?: throw ResourceNotFoundException("error.scheduled_notification.not_found")
        return toDetailResponse(entity)
    }

    @Transactional
    fun create(adminId: UUID, request: ScheduledNotificationRequest): ScheduledNotificationDetailResponse {
        validateRequest(request)
        val now = Instant.now()
        val normalizedUserIds = request.userIds?.distinct()?.toSet() ?: emptySet()
        val effectiveRole = if (normalizedUserIds.isNotEmpty()) null else request.role
        val effectiveStageId = resolveEffectiveStageId(normalizedUserIds, effectiveRole, request.educationalStageId)
        val normalizedInterval = normalizeInterval(request.recurrenceType, request.intervalValue)
        val normalizedDaysOfWeek = if (request.recurrenceType == NotificationRecurrenceType.WEEKLY) {
            request.daysOfWeek.toSet()
        } else {
            emptySet()
        }
        val normalizedDaysOfMonth = if (request.recurrenceType == NotificationRecurrenceType.MONTHLY) {
            request.daysOfMonth.toSet()
        } else {
            emptySet()
        }

        val nextRunAt = if (request.active) {
            recurrenceCalculator.computeNextRunAt(
                recurrenceType = request.recurrenceType,
                intervalValue = normalizedInterval,
                sendTime = request.sendTime,
                daysOfWeek = normalizedDaysOfWeek,
                daysOfMonth = normalizedDaysOfMonth,
                startDate = request.startDate,
                endDate = request.endDate,
                afterInstant = now
            ) ?: throw IllegalArgumentException("error.scheduled_notification.no_future_run")
        } else {
            null
        }

        val saved = scheduledNotificationRepository.save(
            ScheduledNotification(
                name = request.name.trim(),
                title = request.title.trim(),
                body = request.body.trim(),
                targetRole = effectiveRole,
                educationalStageId = effectiveStageId,
                targetUserIds = normalizedUserIds,
                dataPayload = sanitizePayload(request.dataPayload),
                recurrenceType = request.recurrenceType,
                intervalValue = normalizedInterval,
                sendTime = request.sendTime,
                daysOfWeek = normalizedDaysOfWeek,
                daysOfMonth = normalizedDaysOfMonth,
                startDate = request.startDate,
                endDate = request.endDate,
                active = request.active,
                nextRunAt = nextRunAt,
                createdById = adminId,
                createdAt = now,
                updatedAt = now
            )
        )
        applicationEventPublisher.publishEvent(ScheduledNotificationChangedEvent)
        return toDetailResponse(saved)
    }

    @Transactional
    fun update(id: Long, request: ScheduledNotificationRequest): ScheduledNotificationDetailResponse {
        val existing = scheduledNotificationRepository.findByIdOrNull(id)
            ?: throw ResourceNotFoundException("error.scheduled_notification.not_found")
        validateRequest(request)

        val now = Instant.now()
        val normalizedUserIds = request.userIds?.distinct()?.toSet() ?: emptySet()
        val effectiveRole = if (normalizedUserIds.isNotEmpty()) null else request.role
        val effectiveStageId = resolveEffectiveStageId(normalizedUserIds, effectiveRole, request.educationalStageId)
        val normalizedInterval = normalizeInterval(request.recurrenceType, request.intervalValue)
        val normalizedDaysOfWeek = if (request.recurrenceType == NotificationRecurrenceType.WEEKLY) {
            request.daysOfWeek.toSet()
        } else {
            emptySet()
        }
        val normalizedDaysOfMonth = if (request.recurrenceType == NotificationRecurrenceType.MONTHLY) {
            request.daysOfMonth.toSet()
        } else {
            emptySet()
        }

        val nextRunAt = if (request.active) {
            recurrenceCalculator.computeNextRunAt(
                recurrenceType = request.recurrenceType,
                intervalValue = normalizedInterval,
                sendTime = request.sendTime,
                daysOfWeek = normalizedDaysOfWeek,
                daysOfMonth = normalizedDaysOfMonth,
                startDate = request.startDate,
                endDate = request.endDate,
                afterInstant = now
            ) ?: throw IllegalArgumentException("error.scheduled_notification.no_future_run")
        } else {
            null
        }

        val updated = scheduledNotificationRepository.save(
            existing.copy(
                name = request.name.trim(),
                title = request.title.trim(),
                body = request.body.trim(),
                targetRole = effectiveRole,
                educationalStageId = effectiveStageId,
                targetUserIds = normalizedUserIds,
                dataPayload = sanitizePayload(request.dataPayload),
                recurrenceType = request.recurrenceType,
                intervalValue = normalizedInterval,
                sendTime = request.sendTime,
                daysOfWeek = normalizedDaysOfWeek,
                daysOfMonth = normalizedDaysOfMonth,
                startDate = request.startDate,
                endDate = request.endDate,
                active = request.active,
                nextRunAt = nextRunAt,
                updatedAt = now
            )
        )
        applicationEventPublisher.publishEvent(ScheduledNotificationChangedEvent)
        return toDetailResponse(updated)
    }

    @Transactional
    fun toggleActive(id: Long, active: Boolean): ScheduledNotificationSummaryResponse {
        val existing = scheduledNotificationRepository.findByIdOrNull(id)
            ?: throw ResourceNotFoundException("error.scheduled_notification.not_found")
        val now = Instant.now()
        val nextRunAt = if (active) {
            recurrenceCalculator.computeNextRunAt(
                recurrenceType = existing.recurrenceType,
                intervalValue = existing.intervalValue,
                sendTime = existing.sendTime,
                daysOfWeek = existing.daysOfWeek,
                daysOfMonth = existing.daysOfMonth,
                startDate = existing.startDate,
                endDate = existing.endDate,
                afterInstant = now
            ) ?: throw IllegalArgumentException("error.scheduled_notification.no_future_run")
        } else {
            null
        }

        val updated = scheduledNotificationRepository.save(
            existing.copy(
                active = active,
                nextRunAt = nextRunAt,
                updatedAt = now
            )
        )
        applicationEventPublisher.publishEvent(ScheduledNotificationChangedEvent)

        val stageName = resolveStageName(updated.educationalStageId)
        return toSummaryResponse(
            entity = updated,
            educationalStageName = stageName,
            targetUserCount = updated.targetUserIds.size
        )
    }

    @Transactional
    fun delete(id: Long) {
        if (!scheduledNotificationRepository.existsById(id)) {
            throw ResourceNotFoundException("error.scheduled_notification.not_found")
        }
        scheduledNotificationRepository.deleteById(id)
        applicationEventPublisher.publishEvent(ScheduledNotificationChangedEvent)
    }

    @Transactional(readOnly = true)
    fun findEarliestNextRunAt(): Instant? {
        return scheduledNotificationRepository.findEarliestNextRunAt()
    }

    fun processDueNotifications(): Boolean {
        val now = Instant.now()
        val dueIds = scheduledNotificationRepository.findDueIds(now, PageRequest.of(0, 50)).content
        var allSucceeded = true
        for (scheduleId in dueIds) {
            try {
                transactionTemplate.executeWithoutResult {
                    processSingleDueSchedule(scheduleId, now)
                }
            } catch (e: Exception) {
                allSucceeded = false
                log.error("Failed to process scheduled notification id=$scheduleId: ${e.message}", e)
            }
        }
        return allSucceeded
    }

    private fun processSingleDueSchedule(scheduleId: Long, now: Instant) {
        val schedule = scheduledNotificationRepository.findByIdForUpdate(scheduleId) ?: return
        val scheduledNextRun = schedule.nextRunAt
        if (!schedule.active || scheduledNextRun == null || scheduledNextRun.isAfter(now)) {
            return
        }

        val nextRunAfterNow = recurrenceCalculator.computeNextRunAt(
            recurrenceType = schedule.recurrenceType,
            intervalValue = schedule.intervalValue,
            sendTime = schedule.sendTime,
            daysOfWeek = schedule.daysOfWeek,
            daysOfMonth = schedule.daysOfMonth,
            startDate = schedule.startDate,
            endDate = schedule.endDate,
            afterInstant = now,
            previousRunAt = scheduledNextRun
        )

        val targetUserIds = schedule.targetUserIds.toList().takeIf { it.isNotEmpty() }
        val payload = schedule.dataPayload.takeIf { it.isNotEmpty() }
        var sentTimestamp = schedule.lastSentAt
        try {
            adminNotificationService.sendNotification(
                AdminSendNotificationRequest(
                    title = schedule.title,
                    body = schedule.body,
                    userIds = targetUserIds,
                    role = schedule.targetRole,
                    educationalStageId = schedule.educationalStageId,
                    dataPayload = payload
                )
            )
            sentTimestamp = now
        } catch (e: IllegalArgumentException) {
            log.warn("Skipping scheduled notification id=$scheduleId dispatch: ${e.message}")
        }

        scheduledNotificationRepository.save(
            schedule.copy(
                lastSentAt = sentTimestamp,
                nextRunAt = nextRunAfterNow,
                active = nextRunAfterNow != null,
                updatedAt = now
            )
        )
    }

    private fun validateRequest(request: ScheduledNotificationRequest) {
        if (request.startDate != null && request.endDate != null && request.endDate.isBefore(request.startDate)) {
            throw IllegalArgumentException("error.scheduled_notification.invalid_date_range")
        }
        when (request.recurrenceType) {
            NotificationRecurrenceType.HOURLY,
            NotificationRecurrenceType.DAILY -> {
                if (request.intervalValue < 1) {
                    throw IllegalArgumentException("error.scheduled_notification.invalid_interval")
                }
            }
            NotificationRecurrenceType.WEEKLY -> {
                if (request.daysOfWeek.isEmpty()) {
                    throw IllegalArgumentException("error.scheduled_notification.days_of_week_required")
                }
            }
            NotificationRecurrenceType.MONTHLY -> {
                if (request.daysOfMonth.isEmpty()) {
                    throw IllegalArgumentException("error.scheduled_notification.days_of_month_required")
                }
                if (request.daysOfMonth.any { it !in 1..31 }) {
                    throw IllegalArgumentException("error.scheduled_notification.invalid_day_of_month")
                }
            }
        }
    }

    private fun normalizeInterval(type: NotificationRecurrenceType, intervalValue: Int): Int {
        return when (type) {
            NotificationRecurrenceType.HOURLY,
            NotificationRecurrenceType.DAILY -> intervalValue
            NotificationRecurrenceType.WEEKLY,
            NotificationRecurrenceType.MONTHLY -> 1
        }
    }

    private fun resolveEffectiveStageId(
        userIds: Set<UUID>,
        role: UserRole?,
        educationalStageId: Long?
    ): Long? {
        if (userIds.isNotEmpty()) return null
        if (role != null && role != UserRole.KHADEM && role != UserRole.MAKHDOOM) return null
        return educationalStageId
    }

    private fun sanitizePayload(payload: Map<String, String>?): Map<String, String> {
        if (payload.isNullOrEmpty()) return emptyMap()
        return payload.entries
            .filter { it.key.isNotBlank() && it.value.isNotBlank() }
            .associate { it.key.trim() to it.value.trim() }
    }

    private fun resolveStageName(stageId: Long?): String? {
        if (stageId == null) return null
        val stage = educationalStageRepository.findByIdOrNull(stageId) ?: return null
        val isEn = LocaleContextHolder.getLocale().language.startsWith("en", ignoreCase = true)
        return if (isEn) stage.nameEn else stage.nameAr
    }

    private fun toSummaryResponse(
        entity: ScheduledNotification,
        educationalStageName: String?,
        targetUserCount: Int
    ): ScheduledNotificationSummaryResponse {
        return ScheduledNotificationSummaryResponse(
            id = entity.id,
            name = entity.name,
            title = entity.title,
            body = entity.body,
            recurrenceType = entity.recurrenceType,
            intervalValue = entity.intervalValue,
            sendTime = entity.sendTime,
            daysOfWeek = entity.daysOfWeek.sortedBy { it.value },
            daysOfMonth = entity.daysOfMonth.sorted(),
            startDate = entity.startDate,
            endDate = entity.endDate,
            active = entity.active,
            nextRunAt = entity.nextRunAt,
            lastSentAt = entity.lastSentAt,
            targetRole = entity.targetRole,
            educationalStageId = entity.educationalStageId,
            educationalStageName = educationalStageName,
            targetUserCount = targetUserCount
        )
    }

    private fun toDetailResponse(entity: ScheduledNotification): ScheduledNotificationDetailResponse {
        val isEn = LocaleContextHolder.getLocale().language.startsWith("en", ignoreCase = true)
        val stageName = resolveStageName(entity.educationalStageId)
        val users = if (entity.targetUserIds.isEmpty()) {
            emptyList()
        } else {
            scheduledNotificationRepository.findTargetUserSummariesByIds(entity.targetUserIds).map { user ->
                val userStageName = if (isEn) {
                    user.getMakhdoomStageEn() ?: user.getKhademStageEn()
                } else {
                    user.getMakhdoomStageAr() ?: user.getKhademStageAr()
                }
                val userYearName = if (isEn) {
                    user.getMakhdoomYearEn() ?: user.getKhademYearEn()
                } else {
                    user.getMakhdoomYearAr() ?: user.getKhademYearAr()
                }
                val fullName = listOf(user.getFirstName(), user.getSecondName(), user.getThirdName(), user.getLastName())
                    .filter { it.isNotBlank() }
                    .joinToString(" ")
                AttendeeUserPreviewResponse(
                    id = user.getId().toString(),
                    name = fullName,
                    role = user.getRole(),
                    stageName = userStageName,
                    yearName = userYearName,
                    code = user.getCode(),
                    imageUrl = resolveUrl(imagesBaseUrl, user.getImageUrl())
                )
            }
        }

        return ScheduledNotificationDetailResponse(
            id = entity.id,
            name = entity.name,
            title = entity.title,
            body = entity.body,
            recurrenceType = entity.recurrenceType,
            intervalValue = entity.intervalValue,
            sendTime = entity.sendTime,
            daysOfWeek = entity.daysOfWeek.sortedBy { it.value },
            daysOfMonth = entity.daysOfMonth.sorted(),
            startDate = entity.startDate,
            endDate = entity.endDate,
            active = entity.active,
            nextRunAt = entity.nextRunAt,
            lastSentAt = entity.lastSentAt,
            targetRole = entity.targetRole,
            educationalStageId = entity.educationalStageId,
            educationalStageName = stageName,
            targetUsers = users,
            dataPayload = entity.dataPayload
        )
    }
}
