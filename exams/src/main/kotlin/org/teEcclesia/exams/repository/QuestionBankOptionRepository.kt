package org.teEcclesia.exams.repository

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.teEcclesia.exams.entity.QuestionBankOption

interface QuestionBankOptionRepository : JpaRepository<QuestionBankOption, Long> {
    fun findByQuestionIdOrderByDisplayOrderAsc(questionId: Long): List<QuestionBankOption>

    fun findByQuestionIdInOrderByQuestionIdAscDisplayOrderAsc(questionIds: Collection<Long>): List<QuestionBankOption>

    @Modifying
    @Query("DELETE FROM QuestionBankOption o WHERE o.question.id = :questionId")
    fun deleteByQuestionId(@Param("questionId") questionId: Long)
}
