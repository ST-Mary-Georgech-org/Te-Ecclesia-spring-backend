package org.teEcclesia.materials.api.dto.request

import java.time.Instant

data class ScheduleMaterialRequest(
    val scheduledPublishAt: Instant,
    val notifyOnPublish: Boolean
)
