package org.teEcclesia.exams.repository

import org.springframework.data.jpa.repository.EntityGraph
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.teEcclesia.exams.entity.ExamAttemptQuestion
import java.util.UUID

interface ExamAttemptQuestionRepository : JpaRepository<ExamAttemptQuestion, Long> {

    @EntityGraph(attributePaths = ["question", "question.topic"])
    fun findByAttemptIdOrderByQuestionOrderAsc(attemptId: UUID): List<ExamAttemptQuestion>

    fun findByAttemptIdAndQuestionId(attemptId: UUID, questionId: Long): ExamAttemptQuestion?

    fun existsByQuestionId(questionId: Long): Boolean

    @Query("""
        SELECT DISTINCT COALESCE(q.rootQuestionId, q.id)
        FROM ExamAttemptQuestion aq
        JOIN aq.attempt a
        JOIN aq.question q
        WHERE a.user.id = :userId
        AND a.exam.level.id = :levelId
    """)
    fun findSeenRootQuestionIdsByUserAndLevel(
        @Param("userId") userId: UUID,
        @Param("levelId") levelId: Long
    ): Set<Long>
}
