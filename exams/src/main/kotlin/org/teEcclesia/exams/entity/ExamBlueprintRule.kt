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
import jakarta.persistence.JoinTable
import jakarta.persistence.ManyToMany
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import org.hibernate.annotations.BatchSize
import org.hibernate.envers.Audited
import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType

@Audited
@Entity
@BatchSize(size = 50)
@Table(
    name = "exam_blueprint_rules",
    schema = "exams",
    indexes = [
        Index(name = "idx_blueprint_rules_exam", columnList = "exam_id, display_order")
    ]
)
data class ExamBlueprintRule(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "exam_id", nullable = false)
    val exam: Exam,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "topic_id", nullable = true)
    val topic: QuestionTopic? = null,

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
        name = "exam_blueprint_rule_lessons",
        schema = "exams",
        joinColumns = [JoinColumn(name = "rule_id")],
        inverseJoinColumns = [JoinColumn(name = "lesson_id")]
    )
    @BatchSize(size = 50)
    val lessons: Set<QuestionTopicLesson> = emptySet(),

    @Enumerated(EnumType.STRING)
    @Column(name = "question_type", nullable = true, length = 32)
    val questionType: QuestionType? = null,

    @Enumerated(EnumType.STRING)
    @Column(name = "difficulty", nullable = true, length = 16)
    val difficulty: QuestionDifficulty? = null,

    @Column(name = "question_count", nullable = false)
    val questionCount: Int,

    @Column(name = "display_order", nullable = false)
    val displayOrder: Int
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ExamBlueprintRule) return false
        return id != 0L && id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}
