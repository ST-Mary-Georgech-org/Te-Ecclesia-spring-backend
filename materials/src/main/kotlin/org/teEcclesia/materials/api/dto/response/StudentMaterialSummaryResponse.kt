package org.teEcclesia.materials.api.dto.response

import java.time.Instant

data class StudentMaterialSummaryResponse(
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
    val pinnedByAdmin: Boolean,
    val publishedAt: Instant?,
    val studied: Boolean,
    val bookmarked: Boolean,
    val openCount: Int,
    val attachments: List<MaterialAttachmentResponse>
)
