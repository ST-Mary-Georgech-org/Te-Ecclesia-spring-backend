package org.teEcclesia.exams.api.dto.request

import java.util.UUID

data class SubmitMatchedPairRequest(
    val leftOptionId: Long,
    val rightMatchKey: UUID
)
