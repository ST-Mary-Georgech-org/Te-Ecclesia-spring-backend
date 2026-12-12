package org.teEcclesia.exams.api.dto.request

import org.teEcclesia.exams.entity.enums.ResourceLinkInteractionType
import java.time.Instant

data class RecordResourceInteractionRequest(
    val interactionType: ResourceLinkInteractionType,
    val occurredAt: Instant?
)
