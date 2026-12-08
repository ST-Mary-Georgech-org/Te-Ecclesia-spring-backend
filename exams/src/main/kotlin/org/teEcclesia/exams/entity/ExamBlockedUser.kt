package org.teEcclesia.exams.entity

import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import org.hibernate.envers.Audited
import org.teEcclesia.identity.entity.User

@Audited
@Entity
@Table(
    name = "exam_blocked_users",
    schema = "exams",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_exam_blocked_users_exam_user", columnNames = ["exam_id", "user_id"])
    ],
    indexes = [
        Index(name = "idx_exam_blocked_users_exam", columnList = "exam_id"),
        Index(name = "idx_exam_blocked_users_user", columnList = "user_id")
    ]
)
data class ExamBlockedUser(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "exam_id", nullable = false)
    val exam: Exam,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    val user: User
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ExamBlockedUser) return false
        return id != 0L && id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}
