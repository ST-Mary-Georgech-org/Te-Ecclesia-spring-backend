package org.teEcclesia.materials.repository

import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.teEcclesia.materials.entity.MaterialAttachment
import org.teEcclesia.materials.entity.enums.MaterialStatus
import org.teEcclesia.materials.repository.projection.LargestAttachmentProjection

interface MaterialAttachmentRepository : JpaRepository<MaterialAttachment, Long> {

    fun findAllByMaterialIdOrderByDisplayOrderAscIdAsc(materialId: Long): List<MaterialAttachment>

    fun findAllByMaterialIdInOrderByDisplayOrderAscIdAsc(materialIds: Collection<Long>): List<MaterialAttachment>

    fun countByMaterialId(materialId: Long): Long

    @Query("SELECT COALESCE(SUM(a.fileSizeBytes), 0) FROM MaterialAttachment a")
    fun sumAllFileSizeBytes(): Long

    @Query(
        value = """
            SELECT a.id AS attachmentId,
                   m.id AS materialId,
                   m.title AS materialTitle,
                   l.id AS levelId,
                   l.name AS levelName,
                   a.title AS attachmentTitle,
                   a.attachmentType AS attachmentType,
                   a.originalFileName AS originalFileName,
                   a.fileSizeBytes AS fileSizeBytes,
                   a.createdAt AS createdAt
            FROM MaterialAttachment a
            JOIN a.material m
            JOIN m.level l
            WHERE a.fileSizeBytes > 0
            ORDER BY a.fileSizeBytes DESC, a.id DESC
        """,
        countQuery = """
            SELECT COUNT(a.id)
            FROM MaterialAttachment a
            WHERE a.fileSizeBytes > 0
        """
    )
    fun findLargestAttachmentsPage(pageable: Pageable): Page<LargestAttachmentProjection>

    @Query("""
        SELECT a.id
        FROM MaterialAttachment a
        JOIN a.material m
        WHERE a.id IN :attachmentIds
        AND m.status = :publishedStatus
    """)
    fun findActivePublishedAttachmentIds(
        @Param("attachmentIds") attachmentIds: Collection<Long>,
        @Param("publishedStatus") publishedStatus: MaterialStatus
    ): List<Long>
}
