package org.teEcclesia.exams.api.dto.response

import com.fasterxml.jackson.annotation.JsonProperty

data class AdminBankQuestionOptionResponse(
    val id: Long,
    val optionText: String,
    val imageUrl: String?,
    val matchText: String?,
    val displayOrder: Int,
    val correctOrder: Int?,
    @get:JsonProperty("isCorrect")
    val isCorrect: Boolean
)
