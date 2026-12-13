package org.teEcclesia.materials.repository

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.teEcclesia.materials.entity.MaterialAttachmentInteraction
import org.teEcclesia.materials.repository.projection.AttachmentInteractionStatsProjection
import java.util.UUID

interface MaterialAttachmentInteractionRepository : JpaRepository<MaterialAttachmentInteraction, UUID> {

    fun findByAttachmentIdAndUserId(attachmentId: Long, userId: UUID): MaterialAttachmentInteraction?

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM MaterialAttachmentInteraction i WHERE i.material.id = :materialId")
    fun deleteAllByMaterialId(@Param("materialId") materialId: Long)

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM MaterialAttachmentInteraction i WHERE i.attachment.id = :attachmentId")
    fun deleteAllByAttachmentId(@Param("attachmentId") attachmentId: Long)

    @Query("""
        SELECT i.attachment.id AS attachmentId,
               COUNT(CASE WHEN i.openCount > 0 THEN 1 END) AS uniqueViewers,
               COALESCE(SUM(i.openCount), 0) AS totalOpens,
               COUNT(CASE WHEN i.downloadCount > 0 THEN 1 END) AS uniqueDownloaders,
               COALESCE(SUM(i.downloadCount), 0) AS totalDownloads
        FROM MaterialAttachmentInteraction i
        WHERE i.material.id = :materialId
        GROUP BY i.attachment.id
    """)
    fun findStatsByMaterialId(
        @Param("materialId") materialId: Long
    ): List<AttachmentInteractionStatsProjection>
}
