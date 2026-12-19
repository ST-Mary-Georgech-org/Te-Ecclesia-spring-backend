package org.teEcclesia.exams.api.dto.response

data class ManualGradeImportConfirmResponse(
    val gradedAnswersCount: Int,
    val updatedAttemptsCount: Int,
    val fullyGradedAttemptsCount: Int,
    val skippedUnchangedCount: Int
)
