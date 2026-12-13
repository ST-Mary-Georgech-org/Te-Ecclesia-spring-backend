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
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import org.hibernate.annotations.BatchSize
import org.hibernate.envers.Audited
import org.teEcclesia.materials.entity.enums.MaterialAttachmentType
import org.teEcclesia.materials.entity.enums.MaterialLinkProvider
import java.time.Instant
import java.util.UUID

@Audited
@Entity
@BatchSize(size = 30)
@Table(
    name = "material_attachments",
    schema = "materials",
    indexes = [
        Index(name = "idx_material_attachments_material_order", columnList = "material_id, display_order")
    ]
)
data class MaterialAttachment(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "material_id", nullable = false)
    val material: Material,

    @Enumerated(EnumType.STRING)
    @Column(name = "attachment_type", nullable = false, length = 32)
    val attachmentType: MaterialAttachmentType,

    @Column(name = "title", nullable = false, length = 255)
    val title: String,

    @Column(name = "display_order", nullable = false)
    val displayOrder: Int = 0,

    @Column(name = "storage_path", nullable = true, length = 1024)
    val storagePath: String? = null,

    @Column(name = "external_url", columnDefinition = "TEXT", nullable = true)
    val externalUrl: String? = null,

    @Enumerated(EnumType.STRING)
    @Column(name = "link_provider", nullable = true, length = 32)
    val linkProvider: MaterialLinkProvider? = null,

    @Column(name = "original_file_name", nullable = true, length = 512)
    val originalFileName: String? = null,

    @Column(name = "mime_type", nullable = true, length = 255)
    val mimeType: String? = null,

    @Column(name = "file_size_bytes", nullable = false)
    val fileSizeBytes: Long = 0L,

    @Column(name = "duration_seconds", nullable = true)
    val durationSeconds: Int? = null,

    @Column(name = "uploaded_by", columnDefinition = "uuid", nullable = false)
    val uploadedBy: UUID,

    @Column(name = "created_at", nullable = false)
    val createdAt: Instant = Instant.now()
)
