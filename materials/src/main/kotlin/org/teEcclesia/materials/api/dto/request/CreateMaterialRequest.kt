package org.teEcclesia.materials.api.dto.request

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

data class CreateMaterialRequest(
    @field:NotBlank(message = "error.materials.title_required")
    @field:Size(max = 255, message = "error.materials.title_too_long")
    val title: String,
    val description: String?,
    val levelId: Long,
    val topicId: Long?,
    val lessonId: Long?,
    val linkedExamId: Long?,
    val targetYearIds: List<Long>,
    val pinnedByAdmin: Boolean
)
