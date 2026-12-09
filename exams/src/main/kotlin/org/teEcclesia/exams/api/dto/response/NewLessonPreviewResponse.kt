package org.teEcclesia.exams.api.dto.response

data class NewLessonPreviewResponse(
    val topicName: String,
    val lessonNumber: Int,
    val lessonTitle: String?
)
