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

@Audited
@Entity
@BatchSize(size = 50)
@Table(
    name = "exam_pinned_questions",
    schema = "exams",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_exam_pinned_question", columnNames = ["exam_id", "question_id"])
    ],
    indexes = [
        Index(name = "idx_pinned_questions_exam", columnList = "exam_id, display_order")
    ]
)
data class ExamPinnedQuestion(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "exam_id", nullable = false)
    val exam: Exam,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "question_id", nullable = false)
    val question: QuestionBank,

    @Column(name = "display_order", nullable = false)
    val displayOrder: Int
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ExamPinnedQuestion) return false
        return id != 0L && id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}
