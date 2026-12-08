package org.teEcclesia.exams.repository

import org.springframework.data.jpa.repository.EntityGraph
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.teEcclesia.exams.entity.ExamAnswer
import org.teEcclesia.exams.entity.enums.AnswerGradingStatus
import org.teEcclesia.exams.repository.projection.AttemptPendingCountProjection
import java.util.UUID

interface ExamAnswerRepository : JpaRepository<ExamAnswer, Long> {

    @EntityGraph(attributePaths = ["attemptQuestion", "question", "question.topic"])
    fun findByAttemptIdOrderByAttemptQuestionQuestionOrderAsc(attemptId: UUID): List<ExamAnswer>

    @Query("""
        SELECT ans.attempt.id AS attemptId, COUNT(ans.id) AS pendingCount
        FROM ExamAnswer ans
        WHERE ans.attempt.id IN :attemptIds
        AND ans.gradingStatus = :status
        GROUP BY ans.attempt.id
    """)
    fun countPendingManualAnswersByAttemptIds(
        @Param("attemptIds") attemptIds: Collection<UUID>,
        @Param("status") status: AnswerGradingStatus
    ): List<AttemptPendingCountProjection>
}
