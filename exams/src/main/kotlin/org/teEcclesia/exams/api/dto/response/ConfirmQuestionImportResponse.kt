package org.teEcclesia.exams.api.dto.response

data class ConfirmQuestionImportResponse(
    val importedCount: Int,
    val createdTopicsCount: Int,
    val createdLessonsCount: Int,
    val questionIds: List<Long>
)
