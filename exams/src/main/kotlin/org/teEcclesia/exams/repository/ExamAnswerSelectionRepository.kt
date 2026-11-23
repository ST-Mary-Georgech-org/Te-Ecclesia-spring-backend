package org.teEcclesia.exams.repository

import org.springframework.data.jpa.repository.EntityGraph
import org.springframework.data.jpa.repository.JpaRepository
import org.teEcclesia.exams.entity.ExamAnswerSelection

interface ExamAnswerSelectionRepository : JpaRepository<ExamAnswerSelection, Long> {

    @EntityGraph(attributePaths = ["option", "matchedOption"])
    fun findByAnswerIdInOrderByIdAsc(answerIds: Collection<Long>): List<ExamAnswerSelection>
}
