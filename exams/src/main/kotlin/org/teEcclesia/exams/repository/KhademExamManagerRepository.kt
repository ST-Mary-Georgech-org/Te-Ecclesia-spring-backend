package org.teEcclesia.exams.repository

import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.teEcclesia.exams.repository.projection.KhademExamManagerProjection
import org.teEcclesia.exams.repository.projection.KhademResponsibleLevelProjection
import org.teEcclesia.identity.entity.KhademProfile
import org.teEcclesia.identity.entity.enums.UserRole
import org.teEcclesia.identity.entity.enums.UserStatus

interface KhademExamManagerRepository : JpaRepository<KhademProfile, Long> {

    @Query(
        value = """
            SELECT kp.id AS profileId,
                   u.id AS userId,
                   u.code AS code,
                   u.displayName AS displayName,
                   u.firstName AS firstName,
                   u.secondName AS secondName,
                   u.thirdName AS thirdName,
                   u.lastName AS lastName,
                   u.phone AS phone,
                   u.email AS email,
                   u.imageUrl AS imageUrl,
                   kp.canManageExams AS canManageExams,
                   kp.canManageMaterials AS canManageMaterials,
                   kp.canManageAllExamLevels AS canManageAllExamLevels
            FROM KhademProfile kp
            JOIN kp.user u
            WHERE u.deleted = false
            AND u.status = :status
            AND u.role = :role
            AND (:includeAllServants = true OR kp.canManageExams = true OR kp.canManageMaterials = true)
            AND (
                :searchPattern IS NULL
                OR LOWER(u.displayName) LIKE :searchPattern
                OR LOWER(CONCAT(u.firstName, ' ', u.secondName, ' ', u.thirdName, ' ', u.lastName)) LIKE :searchPattern
                OR LOWER(COALESCE(u.code, '')) LIKE :searchPattern
                OR u.phone LIKE :searchPattern
            )
            ORDER BY u.displayName ASC
        """,
        countQuery = """
            SELECT COUNT(kp.id) FROM KhademProfile kp
            JOIN kp.user u
            WHERE u.deleted = false
            AND u.status = :status
            AND u.role = :role
            AND (:includeAllServants = true OR kp.canManageExams = true OR kp.canManageMaterials = true)
            AND (
                :searchPattern IS NULL
                OR LOWER(u.displayName) LIKE :searchPattern
                OR LOWER(CONCAT(u.firstName, ' ', u.secondName, ' ', u.thirdName, ' ', u.lastName)) LIKE :searchPattern
                OR LOWER(COALESCE(u.code, '')) LIKE :searchPattern
                OR u.phone LIKE :searchPattern
            )
        """
    )
    fun findExamManagersPage(
        @Param("status") status: UserStatus,
        @Param("role") role: UserRole,
        @Param("includeAllServants") includeAllServants: Boolean,
        @Param("searchPattern") searchPattern: String?,
        pageable: Pageable
    ): Page<KhademExamManagerProjection>

    @Query("""
        SELECT kp.id AS profileId, l.id AS levelId, l.name AS levelName
        FROM KhademProfile kp
        JOIN kp.responsibleDeaconsSchoolLevels l
        WHERE kp.id IN :profileIds
        ORDER BY l.name ASC
    """)
    fun findResponsibleLevelsByProfileIds(
        @Param("profileIds") profileIds: Collection<Long>
    ): List<KhademResponsibleLevelProjection>
}
