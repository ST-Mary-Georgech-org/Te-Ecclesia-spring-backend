package org.teEcclesia.materials.repository

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.teEcclesia.materials.entity.MaterialStudentState
import org.teEcclesia.materials.repository.projection.MaterialStateStatsProjection
import java.util.UUID

interface MaterialStudentStateRepository : JpaRepository<MaterialStudentState, UUID> {

    fun findByMaterialIdAndUserId(materialId: Long, userId: UUID): MaterialStudentState?

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM MaterialStudentState s WHERE s.material.id = :materialId")
    fun deleteAllByMaterialId(@Param("materialId") materialId: Long)

    @Query("""
        SELECT COUNT(CASE WHEN s.openCount > 0 THEN 1 END) AS uniqueViewers,
               COALESCE(SUM(s.openCount), 0) AS totalOpens,
               COUNT(CASE WHEN s.downloadCount > 0 THEN 1 END) AS uniqueDownloaders,
               COALESCE(SUM(s.downloadCount), 0) AS totalDownloads,
               COALESCE(SUM(s.linkClickCount), 0) AS totalLinkClicks,
               COUNT(CASE WHEN s.studiedAt IS NOT NULL THEN 1 END) AS studiedCount
        FROM MaterialStudentState s
        WHERE s.material.id = :materialId
    """)
    fun findOverviewStatsByMaterialId(
        @Param("materialId") materialId: Long
    ): MaterialStateStatsProjection
}
