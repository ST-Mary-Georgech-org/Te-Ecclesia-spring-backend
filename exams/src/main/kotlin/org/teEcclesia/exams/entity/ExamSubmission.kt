package org.teEcclesia.exams.entity

import jakarta.persistence.CascadeType
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.OneToMany
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import org.hibernate.annotations.BatchSize
import org.hibernate.envers.Audited
import org.teEcclesia.identity.entity.User
import java.time.Instant
import java.util.UUID

@Audited
@Entity
@BatchSize(size = 30)
@Table(
    name = "exam_submissions",
    schema = "exams",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_exam_user_submission", columnNames = ["exam_id", "user_id"])
    ]
)
data class ExamSubmission(
    @Id
    @Column(columnDefinition = "uuid", updatable = false, nullable = false)
    val id: UUID = UUID.randomUUID(),

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "exam_id", nullable = false)
    val exam: Exam,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    val user: User,

    @Column(name = "submitted_at", nullable = false)
    val submittedAt: Instant = Instant.now(),

    @OneToMany(mappedBy = "submission", cascade = [CascadeType.ALL], fetch = FetchType.LAZY)
    val answers: List<ExamAnswer> = emptyList()
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ExamSubmission) return false
        return id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}

