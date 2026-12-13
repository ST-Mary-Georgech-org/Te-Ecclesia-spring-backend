package org.teEcclesia.materials.api.dto.request

import jakarta.validation.constraints.NotEmpty

data class ReorderAttachmentsRequest(
    @field:NotEmpty(message = "error.materials.attachment_ids_required")
    val attachmentIds: List<Long>
)
