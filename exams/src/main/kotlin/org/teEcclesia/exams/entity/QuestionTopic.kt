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
import jakarta.persistence.UniqueConstraint
import org.hibernate.annotations.BatchSize
import org.hibernate.envers.Audited
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolLevel
import java.time.Instant

@Audited
@Entity
@BatchSize(size = 50)
@Table(
    name = "question_topics",
    schema = "exams",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_question_topics_level_name", columnNames = ["level_id", "name"])
    ]
)
data class QuestionTopic(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "level_id", nullable = false)
    val level: DeaconsSchoolLevel,

    @Column(nullable = false, length = 120)
    val name: String,

    @Column(name = "created_at", nullable = false)
    val createdAt: Instant = Instant.now()
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is QuestionTopic) return false
        return id != 0L && id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}
