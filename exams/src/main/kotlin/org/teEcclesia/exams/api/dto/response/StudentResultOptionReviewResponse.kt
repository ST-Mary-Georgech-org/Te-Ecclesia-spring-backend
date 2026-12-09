package org.teEcclesia.exams.api.dto.response

import com.fasterxml.jackson.annotation.JsonProperty

data class StudentResultOptionReviewResponse(
    val id: Long,
    val optionText: String,
    val matchText: String?,
    val correctOrder: Int?,
    @get:JsonProperty("isCorrectOption")
    val isCorrectOption: Boolean?,
    val wasSelectedByStudent: Boolean,
    val studentMatchedText: String?,
    val studentOrder: Int?,
    @get:JsonProperty("isItemCorrect")
    val isItemCorrect: Boolean?
)
