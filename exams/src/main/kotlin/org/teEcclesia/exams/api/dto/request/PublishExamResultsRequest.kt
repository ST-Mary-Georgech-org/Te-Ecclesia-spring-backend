package org.teEcclesia.exams.api.dto.request

import org.teEcclesia.exams.entity.enums.ResultVisibilityMode

data class PublishExamResultsRequest(
    val visibilityMode: ResultVisibilityMode,
    val showCorrectAnswers: Boolean,
    val notifyStudents: Boolean
)
