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
    name = "exam_answer_selections",
    schema = "exams",
    indexes = [
        Index(name = "idx_answer_selections_answer", columnList = "answer_id")
    ]
)
data class ExamAnswerSelection(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "answer_id", nullable = false)
    val answer: ExamAnswer,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "option_id", nullable = true)
    val option: QuestionBankOption? = null,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "matched_option_id", nullable = true)
    val matchedOption: QuestionBankOption? = null,

    @Column(name = "selected_order", nullable = true)
    val selectedOrder: Int? = null,

    @Column(name = "blank_index", nullable = true)
    val blankIndex: Int? = null,

    @Column(name = "blank_text", columnDefinition = "TEXT", nullable = true)
    val blankText: String? = null,

    @Column(name = "is_item_correct", nullable = true)
    val isItemCorrect: Boolean? = null
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ExamAnswerSelection) return false
        return id != 0L && id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}
