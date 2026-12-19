package org.teEcclesia.exams.repository

import jakarta.persistence.LockModeType
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.EntityGraph
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.teEcclesia.exams.entity.ExamAttempt
import org.teEcclesia.exams.entity.enums.AttemptEntrySource
import org.teEcclesia.exams.entity.enums.ExamAttemptStatus
import org.teEcclesia.exams.entity.enums.SubmissionGradingStatus
import org.teEcclesia.exams.repository.projection.AdminSubmissionSummaryProjection
import org.teEcclesia.exams.repository.projection.DirectGradeImportUserProjection
import org.teEcclesia.exams.repository.projection.ExamSubmissionStatsProjection
import org.teEcclesia.exams.repository.projection.GradebookRowProjection
import org.teEcclesia.exams.repository.projection.InsightsAttemptCountsProjection
import org.teEcclesia.exams.repository.projection.LevelAttemptScoreProjection
import org.teEcclesia.exams.repository.projection.LevelStudentProjection
import org.teEcclesia.exams.repository.projection.SubmissionStatusCountProjection
import org.teEcclesia.identity.entity.enums.UserStatus
import java.math.BigDecimal
import java.util.UUID

interface ExamAttemptRepository : JpaRepository<ExamAttempt, UUID> {

    fun findByExamIdAndUserIdAndArchivedAtIsNull(examId: Long, userId: UUID): ExamAttempt?

    fun findByExamIdAndUserIdInAndArchivedAtIsNull(examId: Long, userIds: Collection<UUID>): List<ExamAttempt>

    fun existsByExamIdAndUserIdAndArchivedAtIsNull(examId: Long, userId: UUID): Boolean

    fun existsByIdAndExamId(id: UUID, examId: Long): Boolean

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT a
        FROM ExamAttempt a
        WHERE a.exam.id = :examId
        AND a.user.id = :userId
        AND a.archivedAt IS NULL
    """)
    fun findActiveByExamIdAndUserIdForUpdate(
        @Param("examId") examId: Long,
        @Param("userId") userId: UUID
    ): ExamAttempt?

    @EntityGraph(attributePaths = ["exam", "exam.level", "user", "gradedBy", "archivedBy"])
    fun findDetailedByIdAndExamId(id: UUID, examId: Long): ExamAttempt?

    @Query("""
        SELECT a.exam.id
        FROM ExamAttempt a
        WHERE a.user.id = :userId
        AND a.exam.id IN :examIds
        AND a.attemptStatus = :submittedStatus
        AND a.archivedAt IS NULL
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
        AND a.archivedAt IS NULL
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
                   CONCAT(u.firstName, ' ', u.secondName, ' ', u.thirdName, ' ', u.lastName) AS studentName,
                   u.imageUrl AS studentImageUrl,
                   a.submittedAt AS submittedAt,
                   a.gradingStatus AS gradingStatus,
                   a.autoGradedScore AS autoGradedScore,
                   a.manualGradedScore AS manualGradedScore,
                   a.totalScore AS totalScore,
                   a.maxPossibleScore AS maxPossibleScore,
                   a.appFlavor AS appFlavor,
                   a.submissionReason AS submissionReason,
                   a.resourceLinkOpenedAt AS resourceLinkOpenedAt,
                   a.resourceLinkCopiedAt AS resourceLinkCopiedAt
            FROM ExamAttempt a
            JOIN a.user u
            WHERE a.exam.id = :examId
            AND a.attemptStatus = :submittedStatus
            AND ((:archived = false AND a.archivedAt IS NULL) OR (:archived = true AND a.archivedAt IS NOT NULL))
            AND a.gradingStatus IN :statuses
            ORDER BY a.submittedAt DESC
        """,
        countQuery = """
            SELECT COUNT(a.id)
            FROM ExamAttempt a
            WHERE a.exam.id = :examId
            AND a.attemptStatus = :submittedStatus
            AND ((:archived = false AND a.archivedAt IS NULL) OR (:archived = true AND a.archivedAt IS NOT NULL))
            AND a.gradingStatus IN :statuses
        """
    )
    fun findAdminSubmissionsByExamId(
        @Param("examId") examId: Long,
        @Param("submittedStatus") submittedStatus: ExamAttemptStatus,
        @Param("archived") archived: Boolean,
        @Param("statuses") statuses: Collection<SubmissionGradingStatus>,
        pageable: Pageable
    ): Page<AdminSubmissionSummaryProjection>

    @Query("""
        SELECT a.gradingStatus AS gradingStatus, COUNT(a.id) AS countValue
        FROM ExamAttempt a
        WHERE a.exam.id = :examId
        AND a.attemptStatus = :submittedStatus
        AND a.archivedAt IS NULL
        GROUP BY a.gradingStatus
    """)
    fun countSubmittedByGradingStatus(
        @Param("examId") examId: Long,
        @Param("submittedStatus") submittedStatus: ExamAttemptStatus
    ): List<SubmissionStatusCountProjection>

    fun countByExamIdAndAttemptStatusAndArchivedAtIsNotNull(
        examId: Long,
        attemptStatus: ExamAttemptStatus
    ): Long

    @Query(
        value = """
            SELECT u.id AS studentId,
                   CONCAT(u.firstName, ' ', u.secondName, ' ', u.thirdName, ' ', u.lastName) AS studentName,
                   u.code AS studentCode,
                   y.id AS deaconsYearId,
                   y.name AS deaconsYearName,
                   a.id AS attemptId,
                   a.entrySource AS entrySource,
                   a.attemptStatus AS attemptStatus,
                   a.gradingStatus AS gradingStatus,
                   a.totalScore AS totalScore,
                   a.maxPossibleScore AS maxPossibleScore,
                   a.startedAt AS startedAt,
                   a.submittedAt AS submittedAt,
                   a.gradedAt AS gradedAt,
                   gb.displayName AS gradedByName,
                   a.graderNotes AS graderNotes,
                   a.absentMarkedAt AS absentMarkedAt,
                   a.resourceLinkOpenedAt AS resourceLinkOpenedAt,
                   a.resourceLinkCopiedAt AS resourceLinkCopiedAt
            FROM User u
            LEFT JOIN u.deaconsSchoolYear y
            LEFT JOIN ExamAttempt a ON a.user.id = u.id AND a.exam.id = :examId AND a.archivedAt IS NULL
            LEFT JOIN a.gradedBy gb
            WHERE (
                a.id IS NOT NULL
                OR (
                    u.deleted = false
                    AND u.status = :approvedStatus
                    AND u.deaconsSchoolLevel.id = :levelId
                    AND u.deaconsSchoolYear.id IN :targetYearIds
                    AND EXISTS (
                        SELECT 1 FROM DeaconsSchoolRecord r
                        WHERE r.user.id = u.id AND r.enrolled = true
                    )
                )
            )
            AND (:yearIdFilter = -1L OR y.id = :yearIdFilter)
            AND (
                :searchPattern = ''
                OR LOWER(CONCAT(u.firstName, ' ', u.secondName, ' ', u.thirdName, ' ', u.lastName)) LIKE :searchPattern
                OR LOWER(u.displayName) LIKE :searchPattern
                OR LOWER(COALESCE(u.code, '')) LIKE :searchPattern
            )
            AND (
                :statusMode = 0
                OR (:statusMode = 1 AND a.id IS NOT NULL AND a.absentMarkedAt IS NULL AND a.entrySource = :onlineSource AND a.attemptStatus = :submittedStatus AND a.gradingStatus IN :gradedStatuses)
                OR (:statusMode = 2 AND a.id IS NOT NULL AND a.absentMarkedAt IS NULL AND a.attemptStatus = :submittedStatus AND a.gradingStatus = :pendingStatus)
                OR (:statusMode = 3 AND a.id IS NOT NULL AND a.absentMarkedAt IS NULL AND a.entrySource = :directSource)
                OR (:statusMode = 4 AND a.id IS NOT NULL AND a.absentMarkedAt IS NOT NULL)
                OR (:statusMode = 5 AND a.id IS NULL)
                OR (:statusMode = 6 AND a.id IS NOT NULL AND a.attemptStatus = :inProgressStatus)
            )
            ORDER BY
                CASE WHEN :sortMode = 1 THEN (CASE WHEN a.totalScore IS NULL THEN 1 ELSE 0 END) ELSE 0 END ASC,
                CASE WHEN :sortMode = 1 THEN a.totalScore ELSE NULL END DESC,
                CASE WHEN :sortMode = 2 THEN (CASE WHEN a.totalScore IS NULL THEN 1 ELSE 0 END) ELSE 0 END ASC,
                CASE WHEN :sortMode = 2 THEN a.totalScore ELSE NULL END ASC,
                CASE WHEN :sortMode = 3 THEN (
                    CASE
                        WHEN a.absentMarkedAt IS NOT NULL THEN 4
                        WHEN a.entrySource = :directSource THEN 3
                        WHEN a.attemptStatus = :submittedStatus AND a.gradingStatus = :pendingStatus THEN 2
                        WHEN a.attemptStatus = :submittedStatus THEN 1
                        WHEN a.attemptStatus = :inProgressStatus THEN 5
                        ELSE 6
                    END
                ) ELSE 0 END ASC,
                u.firstName ASC,
                u.secondName ASC,
                u.thirdName ASC,
                u.lastName ASC,
                u.id ASC
        """,
        countQuery = """
            SELECT COUNT(u.id)
            FROM User u
            LEFT JOIN u.deaconsSchoolYear y
            LEFT JOIN ExamAttempt a ON a.user.id = u.id AND a.exam.id = :examId AND a.archivedAt IS NULL
            WHERE (
                a.id IS NOT NULL
                OR (
                    u.deleted = false
                    AND u.status = :approvedStatus
                    AND u.deaconsSchoolLevel.id = :levelId
                    AND u.deaconsSchoolYear.id IN :targetYearIds
                    AND EXISTS (
                        SELECT 1 FROM DeaconsSchoolRecord r
                        WHERE r.user.id = u.id AND r.enrolled = true
                    )
                )
            )
            AND (:yearIdFilter = -1L OR y.id = :yearIdFilter)
            AND (
                :searchPattern = ''
                OR LOWER(CONCAT(u.firstName, ' ', u.secondName, ' ', u.thirdName, ' ', u.lastName)) LIKE :searchPattern
                OR LOWER(u.displayName) LIKE :searchPattern
                OR LOWER(COALESCE(u.code, '')) LIKE :searchPattern
            )
            AND (
                :statusMode = 0
                OR (:statusMode = 1 AND a.id IS NOT NULL AND a.absentMarkedAt IS NULL AND a.entrySource = :onlineSource AND a.attemptStatus = :submittedStatus AND a.gradingStatus IN :gradedStatuses)
                OR (:statusMode = 2 AND a.id IS NOT NULL AND a.absentMarkedAt IS NULL AND a.attemptStatus = :submittedStatus AND a.gradingStatus = :pendingStatus)
                OR (:statusMode = 3 AND a.id IS NOT NULL AND a.absentMarkedAt IS NULL AND a.entrySource = :directSource)
                OR (:statusMode = 4 AND a.id IS NOT NULL AND a.absentMarkedAt IS NOT NULL)
                OR (:statusMode = 5 AND a.id IS NULL)
                OR (:statusMode = 6 AND a.id IS NOT NULL AND a.attemptStatus = :inProgressStatus)
            )
        """
    )
    fun findGradebookRows(
        @Param("examId") examId: Long,
        @Param("levelId") levelId: Long,
        @Param("targetYearIds") targetYearIds: Collection<Long>,
        @Param("approvedStatus") approvedStatus: UserStatus,
        @Param("yearIdFilter") yearIdFilter: Long,
        @Param("searchPattern") searchPattern: String,
        @Param("statusMode") statusMode: Int,
        @Param("sortMode") sortMode: Int,
        @Param("onlineSource") onlineSource: AttemptEntrySource,
        @Param("directSource") directSource: AttemptEntrySource,
        @Param("submittedStatus") submittedStatus: ExamAttemptStatus,
        @Param("inProgressStatus") inProgressStatus: ExamAttemptStatus,
        @Param("pendingStatus") pendingStatus: SubmissionGradingStatus,
        @Param("gradedStatuses") gradedStatuses: Collection<SubmissionGradingStatus>,
        pageable: Pageable
    ): Page<GradebookRowProjection>

    @Query("""
        SELECT COUNT(u.id)
        FROM User u
        LEFT JOIN ExamAttempt a ON a.user.id = u.id AND a.exam.id = :examId AND a.archivedAt IS NULL
        WHERE a.id IS NOT NULL
        OR (
            u.deleted = false
            AND u.status = :approvedStatus
            AND u.deaconsSchoolLevel.id = :levelId
            AND u.deaconsSchoolYear.id IN :targetYearIds
            AND EXISTS (
                SELECT 1 FROM DeaconsSchoolRecord r
                WHERE r.user.id = u.id AND r.enrolled = true
            )
        )
    """)
    fun countEligibleStudentsForExam(
        @Param("examId") examId: Long,
        @Param("levelId") levelId: Long,
        @Param("targetYearIds") targetYearIds: Collection<Long>,
        @Param("approvedStatus") approvedStatus: UserStatus
    ): Long

    @Query("""
        SELECT
            COALESCE(SUM(CASE WHEN a.archivedAt IS NULL AND a.absentMarkedAt IS NULL AND a.entrySource = :onlineSource AND a.attemptStatus = :submittedStatus THEN 1L ELSE 0L END), 0L) AS submittedOnlineCount,
            COALESCE(SUM(CASE WHEN a.archivedAt IS NULL AND a.absentMarkedAt IS NULL AND a.entrySource = :directSource THEN 1L ELSE 0L END), 0L) AS directGradedCount,
            COALESCE(SUM(CASE WHEN a.archivedAt IS NULL AND a.absentMarkedAt IS NULL AND a.attemptStatus = :submittedStatus AND a.gradingStatus IN :gradedStatuses THEN 1L ELSE 0L END), 0L) AS gradedCount,
            COALESCE(SUM(CASE WHEN a.archivedAt IS NULL AND a.absentMarkedAt IS NULL AND a.attemptStatus = :submittedStatus AND a.gradingStatus = :pendingStatus THEN 1L ELSE 0L END), 0L) AS pendingReviewCount,
            COALESCE(SUM(CASE WHEN a.archivedAt IS NULL AND a.attemptStatus = :inProgressStatus THEN 1L ELSE 0L END), 0L) AS inProgressCount,
            COALESCE(SUM(CASE WHEN a.archivedAt IS NULL AND a.absentMarkedAt IS NOT NULL THEN 1L ELSE 0L END), 0L) AS absentCount,
            COALESCE(SUM(CASE WHEN a.archivedAt IS NOT NULL THEN 1L ELSE 0L END), 0L) AS archivedCount
        FROM ExamAttempt a
        WHERE a.exam.id = :examId
    """)
    fun findInsightsAttemptCounts(
        @Param("examId") examId: Long,
        @Param("onlineSource") onlineSource: AttemptEntrySource,
        @Param("directSource") directSource: AttemptEntrySource,
        @Param("submittedStatus") submittedStatus: ExamAttemptStatus,
        @Param("inProgressStatus") inProgressStatus: ExamAttemptStatus,
        @Param("pendingStatus") pendingStatus: SubmissionGradingStatus,
        @Param("gradedStatuses") gradedStatuses: Collection<SubmissionGradingStatus>
    ): InsightsAttemptCountsProjection

    @Query("""
        SELECT a.totalScore
        FROM ExamAttempt a
        WHERE a.exam.id = :examId
        AND a.archivedAt IS NULL
        AND a.absentMarkedAt IS NULL
        AND a.attemptStatus = :submittedStatus
        AND a.gradingStatus IN :gradedStatuses
        AND a.totalScore IS NOT NULL
        ORDER BY a.totalScore ASC
    """)
    fun findGradedScoresByExamIdOrderByScoreAsc(
        @Param("examId") examId: Long,
        @Param("submittedStatus") submittedStatus: ExamAttemptStatus,
        @Param("gradedStatuses") gradedStatuses: Collection<SubmissionGradingStatus>
    ): List<BigDecimal>

    @Query(
        value = """
            SELECT u.id AS studentId,
                   CONCAT(u.firstName, ' ', u.secondName, ' ', u.thirdName, ' ', u.lastName) AS studentName,
                   u.code AS studentCode,
                   y.name AS deaconsYearName
            FROM User u
            LEFT JOIN u.deaconsSchoolYear y
            WHERE u.deleted = false
            AND u.status = :approvedStatus
            AND u.deaconsSchoolLevel.id = :levelId
            AND (:yearIdFilter = -1L OR y.id = :yearIdFilter)
            AND EXISTS (
                SELECT 1 FROM DeaconsSchoolRecord r
                WHERE r.user.id = u.id AND r.enrolled = true
            )
            ORDER BY u.firstName ASC, u.secondName ASC, u.thirdName ASC, u.lastName ASC, u.id ASC
        """,
        countQuery = """
            SELECT COUNT(u.id)
            FROM User u
            LEFT JOIN u.deaconsSchoolYear y
            WHERE u.deleted = false
            AND u.status = :approvedStatus
            AND u.deaconsSchoolLevel.id = :levelId
            AND (:yearIdFilter = -1L OR y.id = :yearIdFilter)
            AND EXISTS (
                SELECT 1 FROM DeaconsSchoolRecord r
                WHERE r.user.id = u.id AND r.enrolled = true
            )
        """
    )
    fun findEnrolledStudentsByLevelId(
        @Param("levelId") levelId: Long,
        @Param("approvedStatus") approvedStatus: UserStatus,
        @Param("yearIdFilter") yearIdFilter: Long,
        pageable: Pageable
    ): Page<LevelStudentProjection>

    @Query("""
        SELECT a.exam.id AS examId,
               a.user.id AS studentId,
               a.totalScore AS totalScore,
               a.maxPossibleScore AS maxPossibleScore,
               a.attemptStatus AS attemptStatus,
               a.gradingStatus AS gradingStatus,
               a.absentMarkedAt AS absentMarkedAt
        FROM ExamAttempt a
        WHERE a.exam.id IN :examIds
        AND a.user.id IN :studentIds
        AND a.archivedAt IS NULL
    """)
    fun findActiveAttemptScoresByExamIdsAndStudentIds(
        @Param("examIds") examIds: Collection<Long>,
        @Param("studentIds") studentIds: Collection<UUID>
    ): List<LevelAttemptScoreProjection>

    @Query("SELECT COUNT(u.id) FROM User u WHERE u.id IN :ids")
    fun countUsersByIdIn(@Param("ids") ids: Collection<UUID>): Long

    @Query("""
        SELECT u.id AS id,
               u.code AS code,
               CONCAT(u.firstName, ' ', u.secondName, ' ', u.thirdName, ' ', u.lastName) AS displayName,
               u.deleted AS deleted,
               u.status AS status,
               l.id AS deaconsSchoolLevelId,
               y.id AS deaconsSchoolYearId,
               y.name AS deaconsSchoolYearName
        FROM User u
        LEFT JOIN u.deaconsSchoolLevel l
        LEFT JOIN u.deaconsSchoolYear y
        WHERE u.code IN :codes
    """)
    fun findDirectGradeImportUsersByCodes(
        @Param("codes") codes: Collection<String>
    ): List<DirectGradeImportUserProjection>

    fun countByExamIdAndAttemptStatusAndGradingStatusAndArchivedAtIsNull(
        examId: Long,
        attemptStatus: ExamAttemptStatus,
        gradingStatus: SubmissionGradingStatus
    ): Long

    @Query("""
        SELECT DISTINCT a.user.id
        FROM ExamAttempt a
        WHERE a.exam.id = :examId
        AND a.attemptStatus = :submittedStatus
        AND a.gradingStatus IN :gradingStatuses
        AND a.archivedAt IS NULL
    """)
    fun findGradedStudentIdsByExamId(
        @Param("examId") examId: Long,
        @Param("submittedStatus") submittedStatus: ExamAttemptStatus,
        @Param("gradingStatuses") gradingStatuses: Collection<SubmissionGradingStatus>
    ): List<UUID>

    @Query("""
        SELECT a
        FROM ExamAttempt a
        WHERE a.user.id = :userId
        AND a.exam.id IN :examIds
        AND a.archivedAt IS NULL
    """)
    fun findActiveByUserIdAndExamIdIn(
        @Param("userId") userId: UUID,
        @Param("examIds") examIds: Collection<Long>
    ): List<ExamAttempt>
}
