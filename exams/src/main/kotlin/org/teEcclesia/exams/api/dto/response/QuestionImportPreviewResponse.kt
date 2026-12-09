package org.teEcclesia.exams.api.dto.response

data class QuestionImportPreviewResponse(
    val totalRows: Int,
    val validCount: Int,
    val invalidCount: Int,
    val newTopicsToCreate: List<String>,
    val newLessonsToCreate: List<NewLessonPreviewResponse>,
    val items: List<ParsedImportQuestionItemResponse>
)
