package org.teEcclesia.materials.api.dto.request

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

data class AddLinkAttachmentRequest(
    @field:NotBlank(message = "error.materials.attachment_title_required")
    @field:Size(max = 255, message = "error.materials.attachment_title_too_long")
    val title: String,
    @field:NotBlank(message = "error.materials.link_url_required")
    @field:Size(max = 2048, message = "error.materials.link_url_too_long")
    val url: String
)
