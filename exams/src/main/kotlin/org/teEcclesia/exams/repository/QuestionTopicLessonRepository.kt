package org.teEcclesia.exams.repository

import org.springframework.data.jpa.repository.JpaRepository
import org.teEcclesia.exams.entity.QuestionTopicLesson

interface QuestionTopicLessonRepository : JpaRepository<QuestionTopicLesson, Long> {
    fun findByTopicIdOrderByLessonNumberAsc(topicId: Long): List<QuestionTopicLesson>

    fun findByTopicIdInOrderByTopicIdAscLessonNumberAsc(topicIds: Collection<Long>): List<QuestionTopicLesson>

    fun findByIdAndTopicId(id: Long, topicId: Long): QuestionTopicLesson?

    fun existsByTopicIdAndLessonNumber(topicId: Long, lessonNumber: Int): Boolean

    fun existsByTopicIdAndLessonNumberAndIdNot(topicId: Long, lessonNumber: Int, id: Long): Boolean

    fun deleteByTopicId(topicId: Long)
}
