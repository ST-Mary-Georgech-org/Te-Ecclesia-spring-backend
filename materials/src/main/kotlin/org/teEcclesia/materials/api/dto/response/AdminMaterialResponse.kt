package org.teEcclesia.materials.api.dto.response

import org.teEcclesia.materials.entity.enums.MaterialStatus
import java.time.Instant

data class AdminMaterialResponse(
    val id: Long,
    val title: String,
    val description: String?,
    val levelId: Long,
    val levelName: String,
    val topicId: Long?,
    val topicName: String?,
    val lessonId: Long?,
    val lessonName: String?,
    val linkedExamId: Long?,
    val linkedExamTitle: String?,
    val targetYears: List<MaterialTargetYearResponse>,
    val status: MaterialStatus,
    val pinnedByAdmin: Boolean,
    val scheduledPublishAt: Instant?,
    val publishedAt: Instant?,
    val archivedAt: Instant?,
    val notifyOnPublish: Boolean,
    val notificationSentAt: Instant?,
    val attachments: List<MaterialAttachmentResponse>,
    val createdAt: Instant,
    val updatedAt: Instant
)
