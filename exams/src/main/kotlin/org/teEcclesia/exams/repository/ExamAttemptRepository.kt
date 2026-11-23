package org.teEcclesia.exams.repository

import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.EntityGraph
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.teEcclesia.exams.entity.ExamAttempt
import org.teEcclesia.exams.entity.enums.ExamAttemptStatus
import org.teEcclesia.exams.entity.enums.SubmissionGradingStatus
import org.teEcclesia.exams.repository.projection.AdminSubmissionSummaryProjection
import org.teEcclesia.exams.repository.projection.ExamSubmissionStatsProjection
import org.teEcclesia.exams.repository.projection.SubmissionStatusCountProjection
import java.util.UUID

interface ExamAttemptRepository : JpaRepository<ExamAttempt, UUID> {

    fun findByExamIdAndUserId(examId: Long, userId: UUID): ExamAttempt?

    @EntityGraph(attributePaths = ["exam", "exam.level", "user", "gradedBy"])
    fun findDetailedByIdAndExamId(id: UUID, examId: Long): ExamAttempt?

    @Query("""
        SELECT a.exam.id
        FROM ExamAttempt a
        WHERE a.user.id = :userId
        AND a.exam.id IN :examIds
        AND a.attemptStatus = :submittedStatus
    """)
    fun findSubmittedExamIdsByUser(
        @Param("userId") userId: UUID,
        @Param("examIds") examIds: Collection<Long>,
        @Param("submittedStatus") submittedStatus: ExamAttemptStatus
    ): Set<Long>

    @Query("""
        SELECT a.exam.id AS examId,
               COUNT(a.id) AS submissionCount,
               COALESCE(SUM(CASE WHEN a.gradingStatus = :pendingStatus THEN 1L ELSE 0L END), 0L) AS pendingReviewCount
        FROM ExamAttempt a
        WHERE a.exam.id IN :examIds
        AND a.attemptStatus = :submittedStatus
        GROUP BY a.exam.id
    """)
    fun findSubmissionStatsByExamIds(
        @Param("examIds") examIds: Collection<Long>,
        @Param("submittedStatus") submittedStatus: ExamAttemptStatus,
        @Param("pendingStatus") pendingStatus: SubmissionGradingStatus
    ): List<ExamSubmissionStatsProjection>

    @Query(
        value = """
            SELECT a.id AS attemptId,
                   u.id AS studentId,
                   u.displayName AS studentName,
                   u.imageUrl AS studentImageUrl,
                   a.submittedAt AS submittedAt,
                   a.gradingStatus AS gradingStatus,
                   a.autoGradedScore AS autoGradedScore,
                   a.manualGradedScore AS manualGradedScore,
                   a.totalScore AS totalScore,
                   a.maxPossibleScore AS maxPossibleScore,
                   a.appFlavor AS appFlavor
            FROM ExamAttempt a
            JOIN a.user u
            WHERE a.exam.id = :examId
            AND a.attemptStatus = :submittedStatus
            AND a.gradingStatus IN :statuses
            ORDER BY a.submittedAt DESC
        """,
        countQuery = """
            SELECT COUNT(a.id)
            FROM ExamAttempt a
            WHERE a.exam.id = :examId
            AND a.attemptStatus = :submittedStatus
            AND a.gradingStatus IN :statuses
        """
    )
    fun findAdminSubmissionsByExamId(
        @Param("examId") examId: Long,
        @Param("submittedStatus") submittedStatus: ExamAttemptStatus,
        @Param("statuses") statuses: Collection<SubmissionGradingStatus>,
        pageable: Pageable
    ): Page<AdminSubmissionSummaryProjection>

    @Query("""
        SELECT a.gradingStatus AS gradingStatus, COUNT(a.id) AS countValue
        FROM ExamAttempt a
        WHERE a.exam.id = :examId
        AND a.attemptStatus = :submittedStatus
        GROUP BY a.gradingStatus
    """)
    fun countSubmittedByGradingStatus(
        @Param("examId") examId: Long,
        @Param("submittedStatus") submittedStatus: ExamAttemptStatus
    ): List<SubmissionStatusCountProjection>
}
