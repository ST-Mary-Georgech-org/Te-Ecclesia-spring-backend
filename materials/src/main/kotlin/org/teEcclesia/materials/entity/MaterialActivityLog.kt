package org.teEcclesia.materials.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.Table
import org.teEcclesia.materials.entity.enums.MaterialActivityAction
import java.time.Instant
import java.util.UUID

@Entity
@Table(
    name = "material_activity_logs",
    schema = "materials",
    indexes = [
        Index(name = "idx_material_activity_logs_level_created", columnList = "level_id, created_at"),
        Index(name = "idx_material_activity_logs_material_created", columnList = "material_id_snapshot, created_at")
    ]
)
data class MaterialActivityLog(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @Column(name = "material_id_snapshot", nullable = false)
    val materialIdSnapshot: Long,

    @Column(name = "material_title_snapshot", nullable = false, length = 255)
    val materialTitleSnapshot: String,

    @Column(name = "level_id", nullable = false)
    val levelId: Long,

    @Column(name = "actor_user_id", columnDefinition = "uuid", nullable = false)
    val actorUserId: UUID,

    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, length = 32)
    val action: MaterialActivityAction,

    @Column(name = "details", columnDefinition = "TEXT", nullable = true)
    val details: String? = null,

    @Column(name = "created_at", nullable = false)
    val createdAt: Instant = Instant.now()
)
