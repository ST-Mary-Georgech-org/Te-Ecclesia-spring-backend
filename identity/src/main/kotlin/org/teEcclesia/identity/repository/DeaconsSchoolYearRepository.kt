package org.teEcclesia.identity.repository

import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolYear

interface DeaconsSchoolYearRepository : JpaRepository<DeaconsSchoolYear, Long> {
    fun findByName(name: String): DeaconsSchoolYear?

    @Query("""
        SELECT y FROM DeaconsSchoolYear y
        WHERE LOWER(y.name) LIKE LOWER(CONCAT('%', :query, '%'))
        ORDER BY
          CASE WHEN LOWER(y.name) = LOWER(:query) THEN 0
               WHEN LOWER(y.name) LIKE LOWER(CONCAT(:query, '%')) THEN 1
               ELSE 2
          END,
          y.name ASC
    """)
    fun searchYears(@Param("query") query: String, pageable: Pageable): Page<DeaconsSchoolYear>
}
