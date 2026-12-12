package org.teEcclesia.exams.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import org.hibernate.annotations.BatchSize
import org.hibernate.envers.Audited
import org.teEcclesia.exams.entity.enums.AppFlavor
import org.teEcclesia.exams.entity.enums.AttemptEntrySource
import org.teEcclesia.exams.entity.enums.ExamAttemptStatus
import org.teEcclesia.exams.entity.enums.ExamSubmissionReason
import org.teEcclesia.exams.entity.enums.SubmissionGradingStatus
import org.teEcclesia.identity.entity.User
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

@Audited
@Entity
@BatchSize(size = 30)
@Table(
    name = "exam_attempts",
    schema = "exams",
    indexes = [
        Index(name = "idx_attempts_exam_user_archived", columnList = "exam_id, user_id, archived_at"),
        Index(name = "idx_attempts_exam_status", columnList = "exam_id, attempt_status, grading_status, submitted_at"),
        Index(name = "idx_attempts_user", columnList = "user_id, exam_id")
    ]
)
data class ExamAttempt(
    @Id
    @Column(name = "id", columnDefinition = "uuid", updatable = false, nullable = false)
    val id: UUID = UUID.randomUUID(),

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "exam_id", nullable = false)
    val exam: Exam,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    val user: User,

    @Enumerated(EnumType.STRING)
    @Column(name = "attempt_status", nullable = false, length = 16)
    val attemptStatus: ExamAttemptStatus = ExamAttemptStatus.IN_PROGRESS,

    @Enumerated(EnumType.STRING)
    @Column(name = "app_flavor", nullable = false, length = 16)
    val appFlavor: AppFlavor = AppFlavor.ADULTS,

    @Column(name = "started_at", nullable = false)
    val startedAt: Instant = Instant.now(),

    @Column(name = "submitted_at", nullable = true)
    val submittedAt: Instant? = null,

    @Enumerated(EnumType.STRING)
    @Column(name = "grading_status", nullable = true, length = 32)
    val gradingStatus: SubmissionGradingStatus? = null,

    @Column(name = "raw_base_points_sum", precision = 8, scale = 2, nullable = false)
    val rawBasePointsSum: BigDecimal,

    @Column(name = "max_possible_score", precision = 8, scale = 2, nullable = false)
    val maxPossibleScore: BigDecimal,

    @Column(name = "auto_graded_score", precision = 8, scale = 2, nullable = false)
    val autoGradedScore: BigDecimal = BigDecimal.ZERO,

    @Column(name = "manual_graded_score", precision = 8, scale = 2, nullable = true)
    val manualGradedScore: BigDecimal? = null,

    @Column(name = "total_score", precision = 8, scale = 2, nullable = true)
    val totalScore: BigDecimal? = null,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "graded_by_id", nullable = true)
    val gradedBy: User? = null,

    @Column(name = "graded_at", nullable = true)
    val gradedAt: Instant? = null,

    @Column(name = "archived_at", nullable = true)
    val archivedAt: Instant? = null,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "archived_by_id", nullable = true)
    val archivedBy: User? = null,

    @Enumerated(EnumType.STRING)
    @Column(name = "submission_reason", nullable = false, length = 32)
    val submissionReason: ExamSubmissionReason = ExamSubmissionReason.NORMAL,

    @Enumerated(EnumType.STRING)
    @Column(name = "entry_source", nullable = false, length = 32, columnDefinition = "varchar(32) default 'ONLINE_SUBMISSION'")
    val entrySource: AttemptEntrySource = AttemptEntrySource.ONLINE_SUBMISSION,

    @Column(name = "grader_notes", columnDefinition = "TEXT", nullable = true)
    val graderNotes: String? = null,

    @Column(name = "absent_marked_at", nullable = true)
    val absentMarkedAt: Instant? = null,

    @Column(name = "resource_link_opened_at", nullable = true)
    val resourceLinkOpenedAt: Instant? = null,

    @Column(name = "resource_link_copied_at", nullable = true)
    val resourceLinkCopiedAt: Instant? = null
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ExamAttempt) return false
        return id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}
