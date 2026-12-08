package org.teEcclesia.exams.repository

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.teEcclesia.exams.entity.ExamGradingLogItem
import org.teEcclesia.exams.repository.projection.ExamGradingLogItemProjection

interface ExamGradingLogItemRepository : JpaRepository<ExamGradingLogItem, Long> {

    @Query("""
        SELECT i.id AS id,
               i.log.id AS logId,
               i.answer.id AS answerId,
               i.questionOrder AS questionOrder,
               i.previousPoints AS previousPoints,
               i.newPoints AS newPoints,
               i.previousFeedback AS previousFeedback,
               i.newFeedback AS newFeedback
        FROM ExamGradingLogItem i
        WHERE i.log.id IN :logIds
        ORDER BY i.log.id ASC, i.questionOrder ASC
    """)
    fun findProjectionsByLogIdInOrderByLogIdAscQuestionOrderAsc(
        @Param("logIds") logIds: Collection<Long>
    ): List<ExamGradingLogItemProjection>
}
