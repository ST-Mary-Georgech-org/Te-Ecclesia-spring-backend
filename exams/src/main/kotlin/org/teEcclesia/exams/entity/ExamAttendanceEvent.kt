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
import org.hibernate.envers.Audited

@Audited
@Entity
@Table(
    name = "exam_attendance_events",
    schema = "exams",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_exam_attendance_events_exam_event", columnNames = ["exam_id", "event_id"])
    ],
    indexes = [
        Index(name = "idx_exam_attendance_events_exam", columnList = "exam_id")
    ]
)
data class ExamAttendanceEvent(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "exam_id", nullable = false)
    val exam: Exam,

    @Column(name = "event_id", nullable = false)
    val eventId: Long
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ExamAttendanceEvent) return false
        return id != 0L && id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}
