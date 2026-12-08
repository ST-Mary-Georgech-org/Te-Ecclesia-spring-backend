package org.teEcclesia.exams.api.dto.request

data class CreatePinnedQuestionRequest(
    val questionId: Long,
    val displayOrder: Int
)
