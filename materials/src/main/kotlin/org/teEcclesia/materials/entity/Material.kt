package org.teEcclesia.materials.entity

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
import org.teEcclesia.exams.entity.Exam
import org.teEcclesia.exams.entity.QuestionTopic
import org.teEcclesia.exams.entity.QuestionTopicLesson
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolLevel
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolYear
import org.teEcclesia.materials.entity.enums.MaterialStatus
import java.time.Instant
import java.util.UUID

@Audited
@Entity
@BatchSize(size = 30)
@Table(
    name = "materials",
    schema = "materials",
    indexes = [
        Index(name = "idx_materials_level_status_published", columnList = "level_id, status, published_at"),
        Index(name = "idx_materials_scheduled_status", columnList = "status, scheduled_publish_at")
    ]
)
data class Material(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @Column(nullable = false, length = 255)
    val title: String,

    @Column(columnDefinition = "TEXT", nullable = true)
    val description: String? = null,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "level_id", nullable = false)
    val level: DeaconsSchoolLevel,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "topic_id", nullable = true)
    val topic: QuestionTopic? = null,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lesson_id", nullable = true)
    val lesson: QuestionTopicLesson? = null,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "linked_exam_id", nullable = true)
    val linkedExam: Exam? = null,

    @BatchSize(size = 50)
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
        name = "material_target_years",
        schema = "materials",
        joinColumns = [JoinColumn(name = "material_id")],
        inverseJoinColumns = [JoinColumn(name = "year_id")]
    )
    val targetYears: Set<DeaconsSchoolYear> = emptySet(),

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    val status: MaterialStatus = MaterialStatus.DRAFT,

    @Column(name = "pinned_by_admin", nullable = false)
    val pinnedByAdmin: Boolean = false,

    @Column(name = "scheduled_publish_at", nullable = true)
    val scheduledPublishAt: Instant? = null,

    @Column(name = "published_at", nullable = true)
    val publishedAt: Instant? = null,

    @Column(name = "archived_at", nullable = true)
    val archivedAt: Instant? = null,

    @Column(name = "archived_by", columnDefinition = "uuid", nullable = true)
    val archivedBy: UUID? = null,

    @Column(name = "notify_on_publish", nullable = false)
    val notifyOnPublish: Boolean = false,

    @Column(name = "notification_sent_at", nullable = true)
    val notificationSentAt: Instant? = null,

    @Column(name = "created_by", columnDefinition = "uuid", nullable = false)
    val createdBy: UUID,

    @Column(name = "updated_by", columnDefinition = "uuid", nullable = false)
    val updatedBy: UUID,

    @Column(name = "created_at", nullable = false)
    val createdAt: Instant = Instant.now(),

    @Column(name = "updated_at", nullable = false)
    val updatedAt: Instant = Instant.now()
)
