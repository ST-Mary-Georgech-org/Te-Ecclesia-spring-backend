package org.teEcclesia.exams.repository

import org.springframework.data.jpa.repository.JpaRepository
import org.teEcclesia.exams.entity.QuestionTopic

interface QuestionTopicRepository : JpaRepository<QuestionTopic, Long> {
    fun findByLevelIdOrderByNameAsc(levelId: Long): List<QuestionTopic>

    fun findByIdAndLevelId(id: Long, levelId: Long): QuestionTopic?

    fun findByIdInAndLevelId(ids: Collection<Long>, levelId: Long): List<QuestionTopic>

    fun existsByLevelIdAndNameIgnoreCase(levelId: Long, name: String): Boolean

    fun existsByLevelIdAndNameIgnoreCaseAndIdNot(levelId: Long, name: String, id: Long): Boolean
}
