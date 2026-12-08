package org.teEcclesia.exams.api.dto.response

data class QuestionTopicResponse(
    val id: Long,
    val levelId: Long,
    val name: String,
    val lessons: List<QuestionTopicLessonResponse>
)
