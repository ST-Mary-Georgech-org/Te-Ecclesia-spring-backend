package org.teEcclesia.materials.repository

import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.teEcclesia.materials.entity.MaterialActivityLog

interface MaterialActivityLogRepository : JpaRepository<MaterialActivityLog, Long> {

    fun findByMaterialIdSnapshotOrderByCreatedAtDesc(
        materialIdSnapshot: Long,
        pageable: Pageable
    ): Page<MaterialActivityLog>

    fun findByLevelIdOrderByCreatedAtDesc(
        levelId: Long,
        pageable: Pageable
    ): Page<MaterialActivityLog>
}
