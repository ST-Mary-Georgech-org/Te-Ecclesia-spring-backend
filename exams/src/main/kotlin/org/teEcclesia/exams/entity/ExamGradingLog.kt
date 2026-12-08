package org.teEcclesia.exams.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import org.hibernate.annotations.BatchSize
import org.teEcclesia.exams.entity.enums.GradingActionType
import org.teEcclesia.identity.entity.User
import java.math.BigDecimal
import java.time.Instant

@Entity
@BatchSize(size = 30)
@Table(
    name = "exam_grading_logs",
    schema = "exams",
    indexes = [
        Index(name = "idx_grading_logs_attempt_created", columnList = "attempt_id, created_at")
    ]
)
data class ExamGradingLog(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "attempt_id", nullable = false)
    val attempt: ExamAttempt,

    @Enumerated(EnumType.STRING)
    @Column(name = "action_type", nullable = false, length = 32)
    val actionType: GradingActionType,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_id", nullable = true)
    val actor: User? = null,

    @Column(name = "previous_max_score", precision = 8, scale = 2, nullable = true)
    val previousMaxScore: BigDecimal? = null,

    @Column(name = "new_max_score", precision = 8, scale = 2, nullable = true)
    val newMaxScore: BigDecimal? = null,

    @Column(name = "previous_total_score", precision = 8, scale = 2, nullable = true)
    val previousTotalScore: BigDecimal? = null,

    @Column(name = "new_total_score", precision = 8, scale = 2, nullable = true)
    val newTotalScore: BigDecimal? = null,

    @Column(name = "created_at", nullable = false)
    val createdAt: Instant = Instant.now()
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ExamGradingLog) return false
        return id != 0L && id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}
