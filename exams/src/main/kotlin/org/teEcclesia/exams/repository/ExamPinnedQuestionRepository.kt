package org.teEcclesia.exams.repository

import org.springframework.data.jpa.repository.EntityGraph
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.teEcclesia.exams.entity.ExamPinnedQuestion
import org.teEcclesia.exams.repository.projection.ExamCountProjection

interface ExamPinnedQuestionRepository : JpaRepository<ExamPinnedQuestion, Long> {

    @EntityGraph(attributePaths = ["question", "question.topic"])
    fun findByExamIdOrderByDisplayOrderAsc(examId: Long): List<ExamPinnedQuestion>

    fun existsByQuestionId(questionId: Long): Boolean

    @Query("""
        SELECT p.exam.id AS examId, COUNT(p.id) AS countValue
        FROM ExamPinnedQuestion p
        WHERE p.exam.id IN :examIds
        GROUP BY p.exam.id
    """)
    fun countPinnedByExamIds(@Param("examIds") examIds: Collection<Long>): List<ExamCountProjection>

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM ExamPinnedQuestion p WHERE p.exam.id = :examId")
    fun deleteByExamId(@Param("examId") examId: Long)
}
