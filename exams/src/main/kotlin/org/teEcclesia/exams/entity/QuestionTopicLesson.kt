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
import java.time.Instant

@Audited
@Entity
@BatchSize(size = 50)
@Table(
    name = "question_topic_lessons",
    schema = "exams",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_topic_lessons_topic_number", columnNames = ["topic_id", "lesson_number"])
    ],
    indexes = [
        Index(name = "idx_topic_lessons_topic", columnList = "topic_id, lesson_number")
    ]
)
data class QuestionTopicLesson(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "topic_id", nullable = false)
    val topic: QuestionTopic,

    @Column(name = "lesson_number", nullable = false)
    val lessonNumber: Int,

    @Column(length = 160, nullable = true)
    val title: String? = null,

    @Column(name = "created_at", nullable = false)
    val createdAt: Instant = Instant.now()
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is QuestionTopicLesson) return false
        return id != 0L && id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}
