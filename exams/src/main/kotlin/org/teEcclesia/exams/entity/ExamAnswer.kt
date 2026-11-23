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
@Table(name = "exam_answers", schema = "exams")
data class ExamAnswer(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "submission_id", nullable = false)
    val submission: ExamSubmission,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "question_id", nullable = false)
    val question: ExamQuestion,

    @Column(columnDefinition = "TEXT", nullable = false)
    val answerText: String
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ExamAnswer) return false
        return id != 0L && id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}

