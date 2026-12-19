package org.teEcclesia.exams.repository

import org.springframework.data.jpa.repository.EntityGraph
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.teEcclesia.exams.entity.ExamAnswerSelection
import org.teEcclesia.exams.repository.projection.AnswerBlankSelectionProjection

interface ExamAnswerSelectionRepository : JpaRepository<ExamAnswerSelection, Long> {

    @EntityGraph(attributePaths = ["option", "matchedOption"])
    fun findByAnswerIdInOrderByIdAsc(answerIds: Collection<Long>): List<ExamAnswerSelection>

    @Query("""
        SELECT s.answer.id AS answerId,
               s.blankIndex AS blankIndex,
               s.blankText AS blankText
        FROM ExamAnswerSelection s
        WHERE s.answer.id IN :answerIds
        ORDER BY s.answer.id ASC, s.blankIndex ASC, s.id ASC
    """)
    fun findBlankSelectionsByAnswerIdIn(
        @Param("answerIds") answerIds: Collection<Long>
    ): List<AnswerBlankSelectionProjection>
}
