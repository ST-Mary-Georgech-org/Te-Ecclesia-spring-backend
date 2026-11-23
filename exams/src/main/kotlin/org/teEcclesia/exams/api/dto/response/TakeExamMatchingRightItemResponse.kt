package org.teEcclesia.exams.api.dto.response

import java.util.UUID

data class TakeExamMatchingRightItemResponse(
    val matchKey: UUID,
    val text: String
)
