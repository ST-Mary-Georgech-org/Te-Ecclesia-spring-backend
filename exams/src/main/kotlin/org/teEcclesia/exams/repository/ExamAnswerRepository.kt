package org.teEcclesia.exams.repository

import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.EntityGraph
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.teEcclesia.exams.entity.ExamAnswer
import org.teEcclesia.exams.entity.enums.AnswerGradingStatus
import org.teEcclesia.exams.entity.enums.ExamAttemptStatus
import org.teEcclesia.exams.repository.projection.AttemptPendingCountProjection
import org.teEcclesia.exams.repository.projection.ManualGradingExportRowProjection
import java.util.UUID

interface ExamAnswerRepository : JpaRepository<ExamAnswer, Long> {

    @EntityGraph(attributePaths = ["attemptQuestion", "question", "question.topic"])
    fun findByAttemptIdOrderByAttemptQuestionQuestionOrderAsc(attemptId: UUID): List<ExamAnswer>

    @EntityGraph(attributePaths = ["attempt", "attemptQuestion"])
    fun findByAttemptIdInOrderByAttemptQuestionQuestionOrderAsc(attemptIds: Collection<UUID>): List<ExamAnswer>

    @EntityGraph(attributePaths = ["attempt", "attempt.user", "attemptQuestion", "question"])
    fun findDetailedByIdInAndAttemptExamId(ids: Collection<Long>, examId: Long): List<ExamAnswer>

    @Query("""
        SELECT ans.attempt.id AS attemptId, COUNT(ans.id) AS pendingCount
        FROM ExamAnswer ans
        WHERE ans.attempt.id IN :attemptIds
        AND ans.gradingStatus = :status
        GROUP BY ans.attempt.id
    """)
    fun countPendingManualAnswersByAttemptIds(
        @Param("attemptIds") attemptIds: Collection<UUID>,
        @Param("status") status: AnswerGradingStatus
    ): List<AttemptPendingCountProjection>

    @Query(
        value = """
            SELECT ans.id AS answerId,
                   att.id AS attemptId,
                   q.id AS questionId,
                   u.code AS studentCode,
                   CONCAT(u.firstName, ' ', u.secondName, ' ', u.thirdName, ' ', u.lastName) AS studentName,
                   y.name AS deaconsYearName,
                   att.startedAt AS startedAt,
                   att.submittedAt AS submittedAt,
                   aq.questionOrder AS questionOrder,
                   t.name AS topicName,
                   l.lessonNumber AS lessonNumber,
                   l.title AS lessonTitle,
                   q.questionType AS questionType,
                   q.difficulty AS difficulty,
                   q.questionText AS questionText,
                   q.hint AS questionHint,
                   q.imageUrl AS questionImageUrl,
                   ans.answerText AS answerText,
                   ans.fileUrl AS fileUrl,
                   ans.fileName AS fileName,
                   ans.audioDurationSeconds AS audioDurationSeconds,
                   aq.scaledPoints AS scaledPoints,
                   ans.gradingStatus AS gradingStatus,
                   ans.graderFeedback AS graderFeedback,
                   ans.earnedPoints AS earnedPoints
            FROM ExamAnswer ans
            JOIN ans.attempt att
            JOIN att.user u
            LEFT JOIN u.deaconsSchoolYear y
            JOIN ans.attemptQuestion aq
            JOIN ans.question q
            LEFT JOIN q.topic t
            LEFT JOIN q.lesson l
            WHERE att.exam.id = :examId
            AND att.attemptStatus = :submittedStatus
            AND att.archivedAt IS NULL
            AND (
                ans.gradingStatus IN :statuses
                OR (q.isAutoGraded = false AND ans.gradingStatus = :autoGradedStatus)
            )
            ORDER BY q.id ASC, u.firstName ASC, u.secondName ASC, u.thirdName ASC, u.lastName ASC, att.id ASC, aq.questionOrder ASC
        """,
        countQuery = """
            SELECT COUNT(ans.id)
            FROM ExamAnswer ans
            JOIN ans.attempt att
            JOIN ans.question q
            WHERE att.exam.id = :examId
            AND att.attemptStatus = :submittedStatus
            AND att.archivedAt IS NULL
            AND (
                ans.gradingStatus IN :statuses
                OR (q.isAutoGraded = false AND ans.gradingStatus = :autoGradedStatus)
            )
        """
    )
    fun findManualGradingExportRows(
        @Param("examId") examId: Long,
        @Param("submittedStatus") submittedStatus: ExamAttemptStatus,
        @Param("statuses") statuses: Collection<AnswerGradingStatus>,
        @Param("autoGradedStatus") autoGradedStatus: AnswerGradingStatus,
        pageable: Pageable
    ): Page<ManualGradingExportRowProjection>

    @Query(
        value = """
            SELECT ans.id AS answerId,
                   att.id AS attemptId,
                   q.id AS questionId,
                   u.code AS studentCode,
                   CONCAT(u.firstName, ' ', u.secondName, ' ', u.thirdName, ' ', u.lastName) AS studentName,
                   y.name AS deaconsYearName,
                   att.startedAt AS startedAt,
                   att.submittedAt AS submittedAt,
                   aq.questionOrder AS questionOrder,
                   t.name AS topicName,
                   l.lessonNumber AS lessonNumber,
                   l.title AS lessonTitle,
                   q.questionType AS questionType,
                   q.difficulty AS difficulty,
                   q.questionText AS questionText,
                   q.hint AS questionHint,
                   q.imageUrl AS questionImageUrl,
                   ans.answerText AS answerText,
                   ans.fileUrl AS fileUrl,
                   ans.fileName AS fileName,
                   ans.audioDurationSeconds AS audioDurationSeconds,
                   aq.scaledPoints AS scaledPoints,
                   ans.gradingStatus AS gradingStatus,
                   ans.graderFeedback AS graderFeedback,
                   ans.earnedPoints AS earnedPoints
            FROM ExamAnswer ans
            JOIN ans.attempt att
            JOIN att.user u
            LEFT JOIN u.deaconsSchoolYear y
            JOIN ans.attemptQuestion aq
            JOIN ans.question q
            LEFT JOIN q.topic t
            LEFT JOIN q.lesson l
            WHERE att.exam.id = :examId
            AND att.attemptStatus = :submittedStatus
            AND att.archivedAt IS NULL
            AND (
                ans.gradingStatus IN :statuses
                OR (q.isAutoGraded = false AND ans.gradingStatus = :autoGradedStatus)
            )
            ORDER BY q.id ASC, ans.id ASC
        """,
        countQuery = """
            SELECT COUNT(ans.id)
            FROM ExamAnswer ans
            JOIN ans.attempt att
            JOIN ans.question q
            WHERE att.exam.id = :examId
            AND att.attemptStatus = :submittedStatus
            AND att.archivedAt IS NULL
            AND (
                ans.gradingStatus IN :statuses
                OR (q.isAutoGraded = false AND ans.gradingStatus = :autoGradedStatus)
            )
        """
    )
    fun findManualGradingExportRowsAnonymous(
        @Param("examId") examId: Long,
        @Param("submittedStatus") submittedStatus: ExamAttemptStatus,
        @Param("statuses") statuses: Collection<AnswerGradingStatus>,
        @Param("autoGradedStatus") autoGradedStatus: AnswerGradingStatus,
        pageable: Pageable
    ): Page<ManualGradingExportRowProjection>
}
