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
import org.hibernate.envers.Audited

@Audited
@Entity
@BatchSize(size = 100)
@Table(
    name = "question_bank_accepted_answers",
    schema = "exams",
    indexes = [
        Index(name = "idx_qbank_accepted_question_blank", columnList = "question_id, blank_index")
    ]
)
data class QuestionBankAcceptedAnswer(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "question_id", nullable = false)
    val question: QuestionBank,

    @Column(name = "blank_index", nullable = false)
    val blankIndex: Int = 0,

    @Column(name = "accepted_text", columnDefinition = "TEXT", nullable = false)
    val acceptedText: String,

    @Column(name = "normalized_text", columnDefinition = "TEXT", nullable = false)
    val normalizedText: String
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is QuestionBankAcceptedAnswer) return false
        return id != 0L && id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}
