package org.teEcclesia.identity.entity

import jakarta.persistence.CollectionTable
import jakarta.persistence.Column
import jakarta.persistence.Convert
import jakarta.persistence.ElementCollection
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.JoinColumn
import jakarta.persistence.Table
import org.hibernate.envers.Audited
import org.teEcclesia.identity.entity.enums.NotificationRecurrenceType
import org.teEcclesia.identity.entity.enums.UserRole
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

@Audited
@Entity
@Table(
    name = "scheduled_notifications",
    schema = "identity",
    indexes = [
        Index(name = "idx_scheduled_notifications_active_next_run", columnList = "active, next_run_at"),
        Index(name = "idx_scheduled_notifications_created_at", columnList = "created_at")
    ]
)
data class ScheduledNotification(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @Column(nullable = false, length = 150)
    val name: String,

    @Column(nullable = false, length = 255)
    val title: String,

    @Column(nullable = false, length = 1000)
    val body: String,

    @Enumerated(EnumType.STRING)
    @Column(name = "target_role", nullable = true)
    val targetRole: UserRole? = null,

    @Column(name = "educational_stage_id", nullable = true)
    val educationalStageId: Long? = null,

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
        name = "scheduled_notification_target_users",
        schema = "identity",
        joinColumns = [JoinColumn(name = "scheduled_notification_id")]
    )
    @Column(name = "user_id", nullable = false)
    val targetUserIds: Set<UUID> = emptySet(),

    @Convert(converter = StringMapToJsonConverter::class)
    @Column(name = "data_payload", columnDefinition = "text default '{}'", nullable = false)
    val dataPayload: Map<String, String> = emptyMap(),

    @Enumerated(EnumType.STRING)
    @Column(name = "recurrence_type", nullable = false)
    val recurrenceType: NotificationRecurrenceType,

    @Column(name = "interval_value", nullable = false)
    val intervalValue: Int = 1,

    @Column(name = "send_time", nullable = false)
    val sendTime: LocalTime,

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(
        name = "scheduled_notification_days_of_week",
        schema = "identity",
        joinColumns = [JoinColumn(name = "scheduled_notification_id")]
    )
    @Enumerated(EnumType.STRING)
    @Column(name = "day_of_week", nullable = false)
    val daysOfWeek: Set<DayOfWeek> = emptySet(),

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(
        name = "scheduled_notification_days_of_month",
        schema = "identity",
        joinColumns = [JoinColumn(name = "scheduled_notification_id")]
    )
    @Column(name = "day_of_month", nullable = false)
    val daysOfMonth: Set<Int> = emptySet(),

    @Column(name = "start_date", nullable = true)
    val startDate: LocalDate? = null,

    @Column(name = "end_date", nullable = true)
    val endDate: LocalDate? = null,

    @Column(nullable = false)
    val active: Boolean = true,

    @Column(name = "next_run_at", nullable = true)
    val nextRunAt: Instant? = null,

    @Column(name = "last_sent_at", nullable = true)
    val lastSentAt: Instant? = null,

    @Column(name = "created_by_id", nullable = false)
    val createdById: UUID,

    @Column(name = "created_at", nullable = false)
    val createdAt: Instant = Instant.now(),

    @Column(name = "updated_at", nullable = false)
    val updatedAt: Instant = Instant.now()
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ScheduledNotification) return false
        return id != 0L && id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}
