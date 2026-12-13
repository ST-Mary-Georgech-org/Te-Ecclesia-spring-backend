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
    name = "material_attachment_interactions",
    schema = "materials",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_material_attachment_interactions_att_user", columnNames = ["attachment_id", "user_id"])
    ],
    indexes = [
        Index(name = "idx_material_attachment_interactions_material", columnList = "material_id")
    ]
)
data class MaterialAttachmentInteraction(
    @Id
    @Column(name = "id", columnDefinition = "uuid", updatable = false, nullable = false)
    val id: UUID = UUID.randomUUID(),

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "attachment_id", nullable = false)
    val attachment: MaterialAttachment,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "material_id", nullable = false)
    val material: Material,

    @Column(name = "user_id", columnDefinition = "uuid", nullable = false)
    val userId: UUID,

    @Column(name = "open_count", nullable = false)
    val openCount: Int = 0,

    @Column(name = "download_count", nullable = false)
    val downloadCount: Int = 0,

    @Column(name = "first_interacted_at", nullable = false)
    val firstInteractedAt: Instant = Instant.now(),

    @Column(name = "last_interacted_at", nullable = false)
    val lastInteractedAt: Instant = Instant.now()
)
