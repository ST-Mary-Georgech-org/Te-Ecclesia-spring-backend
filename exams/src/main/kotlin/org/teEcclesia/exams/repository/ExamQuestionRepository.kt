package org.teEcclesia.exams.repository

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.teEcclesia.exams.entity.ExamQuestion
import org.teEcclesia.exams.repository.projection.ExamQuestionCountProjection

interface ExamQuestionRepository : JpaRepository<ExamQuestion, Long> {
    fun findByExamIdOrderByQuestionOrderAsc(examId: Long): List<ExamQuestion>

    @Query("""
        SELECT q.exam.id AS examId, COUNT(q.id) AS questionCount
        FROM ExamQuestion q
        WHERE q.exam.id IN :examIds
        GROUP BY q.exam.id
    """)
    fun countQuestionsByExamIds(@Param("examIds") examIds: Collection<Long>): List<ExamQuestionCountProjection>
}
