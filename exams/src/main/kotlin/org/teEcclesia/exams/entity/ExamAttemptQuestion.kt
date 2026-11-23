package org.teEcclesia.exams.entity

import jakarta.persistence.Column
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
import org.hibernate.annotations.BatchSize
import org.hibernate.envers.Audited
import java.math.BigDecimal

@Audited
@Entity
@BatchSize(size = 50)
@Table(
    name = "exam_attempt_questions",
    schema = "exams",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_attempt_question", columnNames = ["attempt_id", "question_id"])
    ],
    indexes = [
        Index(name = "idx_attempt_questions_attempt", columnList = "attempt_id, question_order"),
        Index(name = "idx_attempt_questions_question", columnList = "question_id")
    ]
)
data class ExamAttemptQuestion(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "attempt_id", nullable = false)
    val attempt: ExamAttempt,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "question_id", nullable = false)
    val question: QuestionBank,

    @Column(name = "question_order", nullable = false)
    val questionOrder: Int,

    @Column(name = "base_points_snapshot", precision = 6, scale = 2, nullable = false)
    val basePointsSnapshot: BigDecimal,

    @Column(name = "scaled_points", precision = 8, scale = 2, nullable = false)
    val scaledPoints: BigDecimal,

    @Column(name = "options_seed", nullable = false)
    val optionsSeed: Long,

    @Column(name = "is_pinned", nullable = false)
    val isPinned: Boolean
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ExamAttemptQuestion) return false
        return id != 0L && id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}
