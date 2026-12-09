package org.teEcclesia.identity.repository

import org.springframework.data.jpa.repository.EntityGraph
import org.springframework.data.jpa.repository.JpaRepository
import org.teEcclesia.identity.entity.KhademProfile
import java.util.UUID

interface KhademProfileRepository : JpaRepository<KhademProfile, Long> {
    @EntityGraph(attributePaths = ["responsibleDeaconsSchoolLevels"])
    fun findWithExamPermissionsByUserId(userId: UUID): KhademProfile?
}
