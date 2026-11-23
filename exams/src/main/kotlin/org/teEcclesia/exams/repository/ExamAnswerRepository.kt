package org.teEcclesia.exams.repository

import org.springframework.data.jpa.repository.JpaRepository
import org.teEcclesia.exams.entity.ExamAnswer
import java.util.UUID

interface ExamAnswerRepository : JpaRepository<ExamAnswer, Long> {
    fun findBySubmissionId(submissionId: UUID): List<ExamAnswer>
}

