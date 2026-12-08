package org.teEcclesia.exams.repository

import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.teEcclesia.exams.entity.ExamGradingLog
import org.teEcclesia.exams.repository.projection.ExamGradingLogProjection
import java.util.UUID

interface ExamGradingLogRepository : JpaRepository<ExamGradingLog, Long> {

    @Query(
        value = """
            SELECT l.id AS id,
                   l.actionType AS actionType,
                   u.displayName AS actorName,
                   l.previousMaxScore AS previousMaxScore,
                   l.newMaxScore AS newMaxScore,
                   l.previousTotalScore AS previousTotalScore,
                   l.newTotalScore AS newTotalScore,
                   l.createdAt AS createdAt
            FROM ExamGradingLog l
            LEFT JOIN l.actor u
            WHERE l.attempt.id = :attemptId
            ORDER BY l.createdAt DESC, l.id DESC
        """,
        countQuery = """
            SELECT COUNT(l.id)
            FROM ExamGradingLog l
            WHERE l.attempt.id = :attemptId
        """
    )
    fun findProjectionsByAttemptIdOrderByCreatedAtDescIdDesc(
        @Param("attemptId") attemptId: UUID,
        pageable: Pageable
    ): Page<ExamGradingLogProjection>
}
