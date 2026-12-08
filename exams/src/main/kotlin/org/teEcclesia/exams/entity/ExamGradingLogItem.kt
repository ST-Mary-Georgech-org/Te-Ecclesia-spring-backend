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
import org.hibernate.annotations.BatchSize
import java.math.BigDecimal

@Entity
@BatchSize(size = 50)
@Table(
    name = "exam_grading_log_items",
    schema = "exams",
    indexes = [
        Index(name = "idx_grading_log_items_log", columnList = "log_id, question_order")
    ]
)
data class ExamGradingLogItem(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "log_id", nullable = false)
    val log: ExamGradingLog,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "answer_id", nullable = false)
    val answer: ExamAnswer,

    @Column(name = "question_order", nullable = false)
    val questionOrder: Int,

    @Column(name = "previous_points", precision = 8, scale = 2, nullable = true)
    val previousPoints: BigDecimal? = null,

    @Column(name = "new_points", precision = 8, scale = 2, nullable = true)
    val newPoints: BigDecimal? = null,

    @Column(name = "previous_feedback", columnDefinition = "TEXT", nullable = true)
    val previousFeedback: String? = null,

    @Column(name = "new_feedback", columnDefinition = "TEXT", nullable = true)
    val newFeedback: String? = null
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ExamGradingLogItem) return false
        return id != 0L && id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}
