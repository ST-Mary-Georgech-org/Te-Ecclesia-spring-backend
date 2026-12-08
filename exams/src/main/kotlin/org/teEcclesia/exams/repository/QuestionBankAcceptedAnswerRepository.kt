package org.teEcclesia.exams.repository

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.teEcclesia.exams.entity.QuestionBankAcceptedAnswer

interface QuestionBankAcceptedAnswerRepository : JpaRepository<QuestionBankAcceptedAnswer, Long> {
    fun findByQuestionIdOrderByBlankIndexAscIdAsc(questionId: Long): List<QuestionBankAcceptedAnswer>

    fun findByQuestionIdInOrderByQuestionIdAscBlankIndexAscIdAsc(questionIds: Collection<Long>): List<QuestionBankAcceptedAnswer>

    @Modifying
    @Query("DELETE FROM QuestionBankAcceptedAnswer a WHERE a.question.id = :questionId")
    fun deleteByQuestionId(@Param("questionId") questionId: Long)
}
