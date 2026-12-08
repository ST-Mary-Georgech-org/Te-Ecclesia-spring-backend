package org.teEcclesia.exams.api.dto.request

import com.fasterxml.jackson.annotation.JsonProperty

data class SaveBankQuestionOptionRequest(
    val optionText: String,
    val imageUrl: String?,
    val matchText: String?,
    val displayOrder: Int,
    val correctOrder: Int?,
    @param:JsonProperty("isCorrect")
    @get:JsonProperty("isCorrect")
    val isCorrect: Boolean
)
