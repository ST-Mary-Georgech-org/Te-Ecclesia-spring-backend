package org.teEcclesia.materials.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.time.Instant
import java.util.UUID

@Entity
@Table(
    name = "material_student_states",
    schema = "materials",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_material_student_states_material_user", columnNames = ["material_id", "user_id"])
    ],
    indexes = [
        Index(name = "idx_material_student_states_material_user", columnList = "material_id, user_id"),
        Index(name = "idx_material_student_states_user", columnList = "user_id")
    ]
)
data class MaterialStudentState(
    @Id
    @Column(name = "id", columnDefinition = "uuid", updatable = false, nullable = false)
    val id: UUID = UUID.randomUUID(),

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "material_id", nullable = false)
    val material: Material,

    @Column(name = "user_id", columnDefinition = "uuid", nullable = false)
    val userId: UUID,

    @Column(name = "first_opened_at", nullable = true)
    val firstOpenedAt: Instant? = null,

    @Column(name = "last_opened_at", nullable = true)
    val lastOpenedAt: Instant? = null,

    @Column(name = "open_count", nullable = false)
    val openCount: Int = 0,

    @Column(name = "download_count", nullable = false)
    val downloadCount: Int = 0,

    @Column(name = "link_click_count", nullable = false)
    val linkClickCount: Int = 0,

    @Column(name = "studied_at", nullable = true)
    val studiedAt: Instant? = null,

    @Column(name = "bookmarked_at", nullable = true)
    val bookmarkedAt: Instant? = null
)
