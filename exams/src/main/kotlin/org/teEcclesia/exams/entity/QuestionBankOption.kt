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
import java.util.UUID

@Audited
@Entity
@BatchSize(size = 100)
@Table(
    name = "question_bank_options",
    schema = "exams",
    indexes = [
        Index(name = "idx_qbank_options_question", columnList = "question_id, display_order")
    ]
)
data class QuestionBankOption(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "question_id", nullable = false)
    val question: QuestionBank,

    @Column(name = "option_text", columnDefinition = "TEXT", nullable = false)
    val optionText: String,

    @Column(name = "image_url", length = 512, nullable = true)
    val imageUrl: String? = null,

    @Column(name = "match_text", columnDefinition = "TEXT", nullable = true)
    val matchText: String? = null,

    @Column(name = "match_key", columnDefinition = "uuid", nullable = true)
    val matchKey: UUID? = null,

    @Column(name = "display_order", nullable = false)
    val displayOrder: Int,

    @Column(name = "correct_order", nullable = true)
    val correctOrder: Int? = null,

    @Column(name = "is_correct", nullable = false)
    val isCorrect: Boolean = false
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is QuestionBankOption) return false
        return id != 0L && id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}
