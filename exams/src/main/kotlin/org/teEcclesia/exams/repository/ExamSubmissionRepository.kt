package org.teEcclesia.exams.repository

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.teEcclesia.exams.entity.ExamSubmission
import java.util.UUID

interface ExamSubmissionRepository : JpaRepository<ExamSubmission, UUID> {
    fun existsByExamIdAndUserId(examId: Long, userId: UUID): Boolean

    fun findByExamIdAndUserId(examId: Long, userId: UUID): ExamSubmission?

    @Query("SELECT s.exam.id FROM ExamSubmission s WHERE s.user.id = :userId AND s.exam.id IN :examIds")
    fun findSubmittedExamIdsByUser(
        @Param("userId") userId: UUID,
        @Param("examIds") examIds: Collection<Long>
    ): Set<Long>
}

