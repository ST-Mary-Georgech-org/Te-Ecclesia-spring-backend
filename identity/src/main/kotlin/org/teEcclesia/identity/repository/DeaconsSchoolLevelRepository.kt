package org.teEcclesia.identity.repository

import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolLevel

interface DeaconsSchoolLevelRepository : JpaRepository<DeaconsSchoolLevel, Long> {
    fun findByName(name: String): DeaconsSchoolLevel?

    @Query("""
        SELECT l FROM DeaconsSchoolLevel l
        WHERE LOWER(l.name) LIKE LOWER(CONCAT('%', :query, '%'))
        ORDER BY
          CASE WHEN LOWER(l.name) = LOWER(:query) THEN 0
               WHEN LOWER(l.name) LIKE LOWER(CONCAT(:query, '%')) THEN 1
               ELSE 2
          END,
          l.name ASC
    """)
    fun searchLevels(@Param("query") query: String, pageable: Pageable): Page<DeaconsSchoolLevel>
}
