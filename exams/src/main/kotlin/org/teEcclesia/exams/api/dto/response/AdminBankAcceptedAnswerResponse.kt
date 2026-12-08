package org.teEcclesia.exams.api.dto.response

data class AdminBankAcceptedAnswerResponse(
    val id: Long,
    val blankIndex: Int,
    val acceptedText: String
)
