package org.teEcclesia.exams.api.dto.request

data class SubmitBlankAnswerRequest(
    val blankIndex: Int,
    val text: String
)
