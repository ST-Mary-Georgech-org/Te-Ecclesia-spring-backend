package org.teEcclesia.exams.repository

import org.springframework.data.jpa.repository.EntityGraph
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.teEcclesia.exams.entity.ExamBlueprintRule
import org.teEcclesia.exams.repository.projection.ExamCountProjection

interface ExamBlueprintRuleRepository : JpaRepository<ExamBlueprintRule, Long> {

    @EntityGraph(attributePaths = ["topic"])
    fun findByExamIdOrderByDisplayOrderAsc(examId: Long): List<ExamBlueprintRule>

    @Query("""
        SELECT r.exam.id AS examId, COALESCE(SUM(r.questionCount), 0L) AS countValue
        FROM ExamBlueprintRule r
        WHERE r.exam.id IN :examIds
        GROUP BY r.exam.id
    """)
    fun sumRuleQuestionCountsByExamIds(@Param("examIds") examIds: Collection<Long>): List<ExamCountProjection>

    @Modifying
    @Query("UPDATE ExamBlueprintRule r SET r.topic = null WHERE r.topic.id = :topicId")
    fun clearTopicReference(@Param("topicId") topicId: Long)
}
