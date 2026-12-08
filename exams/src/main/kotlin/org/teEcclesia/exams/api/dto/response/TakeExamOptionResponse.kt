package org.teEcclesia.exams.api.dto.response

data class TakeExamOptionResponse(
    val id: Long,
    val optionText: String,
    val imageUrl: String?
)
