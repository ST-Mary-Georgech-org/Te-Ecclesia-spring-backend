package org.teEcclesia.exams.api.dto.response

import com.fasterxml.jackson.annotation.JsonProperty

data class StudentResultBlankReviewResponse(
    val blankIndex: Int,
    val studentText: String,
    val acceptedAnswers: List<String>,
    @get:JsonProperty("isItemCorrect")
    val isItemCorrect: Boolean?
)
