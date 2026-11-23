package org.teEcclesia.exams.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import org.hibernate.annotations.BatchSize
import org.hibernate.envers.Audited

@Audited
@Entity
@BatchSize(size = 50)
@Table(name = "exam_questions", schema = "exams")
data class ExamQuestion(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "exam_id", nullable = false)
    val exam: Exam,

    @Column(columnDefinition = "TEXT", nullable = false)
    val questionText: String,

    @Column(name = "question_order", nullable = false)
    val questionOrder: Int
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ExamQuestion) return false
        return id != 0L && id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}

