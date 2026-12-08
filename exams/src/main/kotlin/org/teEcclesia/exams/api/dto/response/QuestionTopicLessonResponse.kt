package org.teEcclesia.exams.api.dto.response

data class QuestionTopicLessonResponse(
    val id: Long,
    val topicId: Long,
    val lessonNumber: Int,
    val title: String?
)
