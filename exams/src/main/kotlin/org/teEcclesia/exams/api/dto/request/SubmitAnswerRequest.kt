package org.teEcclesia.exams.api.dto.request

import jakarta.validation.Valid

data class SubmitAnswerRequest(
    val questionId: Long,
    val answerText: String?,
    val selectedBoolean: Boolean?,
    val selectedOptionIds: List<Long>?,

    @field:Valid
    val matchedPairs: List<SubmitMatchedPairRequest>?,

    val orderedOptionIds: List<Long>?,

    @field:Valid
    val blankAnswers: List<SubmitBlankAnswerRequest>?,

    val fileUrl: String?,
    val fileName: String?,
    val fileMimeType: String?,
    val fileSizeBytes: Long?,
    val audioDurationSeconds: Int?
)
