package org.teEcclesia.materials.api.dto.request

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

data class UpdateMaterialAttachmentTitleRequest(
    @field:NotBlank(message = "error.materials.attachment_title_required")
    @field:Size(max = 200, message = "error.materials.attachment_title_too_long")
    val title: String
)
