package org.teEcclesia.materials.service

import org.teEcclesia.materials.api.dto.response.AdminMaterialResponse
import org.teEcclesia.materials.api.dto.response.MaterialAttachmentResponse
import org.teEcclesia.materials.api.dto.response.MaterialTargetYearResponse
import org.teEcclesia.materials.entity.Material
import org.teEcclesia.materials.entity.MaterialAttachment
import org.teEcclesia.storage.service.MaterialMediaStorageService

fun MaterialAttachment.toResponse(
    storageService: MaterialMediaStorageService
): MaterialAttachmentResponse {
    return MaterialAttachmentResponse(
        id = id,
        materialId = material.id,
        attachmentType = attachmentType,
        title = title,
        displayOrder = displayOrder,
        fileUrl = storageService.toPublicUrl(storagePath),
        externalUrl = externalUrl,
        linkProvider = linkProvider,
        originalFileName = originalFileName,
        mimeType = mimeType,
        fileSizeBytes = fileSizeBytes,
        durationSeconds = durationSeconds,
        createdAt = createdAt
    )
}

fun Material.toAdminResponse(
    attachments: List<MaterialAttachment>,
    storageService: MaterialMediaStorageService
): AdminMaterialResponse {
    return AdminMaterialResponse(
        id = id,
        title = title,
        description = description,
        levelId = level.id,
        levelName = level.name,
        topicId = topic?.id,
        topicName = topic?.name,
        lessonId = lesson?.id,
        lessonName = lesson?.title,
        linkedExamId = linkedExam?.id,
        linkedExamTitle = linkedExam?.title,
        targetYears = targetYears.sortedBy { it.name }.map { MaterialTargetYearResponse(id = it.id, name = it.name) },
        status = status,
        pinnedByAdmin = pinnedByAdmin,
        scheduledPublishAt = scheduledPublishAt,
        publishedAt = publishedAt,
        archivedAt = archivedAt,
        notifyOnPublish = notifyOnPublish,
        notificationSentAt = notificationSentAt,
        attachments = attachments.map { it.toResponse(storageService) },
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}
