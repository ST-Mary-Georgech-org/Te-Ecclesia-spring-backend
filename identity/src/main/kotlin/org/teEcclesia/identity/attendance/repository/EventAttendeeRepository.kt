package org.teEcclesia.identity.attendance.repository

import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.teEcclesia.identity.attendance.entity.EventAttendee
import org.teEcclesia.identity.attendance.repository.projection.AttendanceExportUserProjection
import org.teEcclesia.identity.attendance.repository.projection.AttendancePairProjection
import org.teEcclesia.identity.attendance.repository.projection.EventAttendeeProjection
import org.teEcclesia.identity.attendance.repository.projection.UserAttendanceHistoryProjection
import org.teEcclesia.identity.entity.enums.UserRole
import org.teEcclesia.identity.entity.enums.UserStatus
import java.util.UUID

interface EventAttendeeRepository : JpaRepository<EventAttendee, Long> {
    @Query("""
        SELECT 
            ea.id as id,
            ea.eventId as eventId,
            ea.registeredAt as registeredAt,
            u.id as userId,
            u.firstName as firstName,
            u.secondName as secondName,
            u.thirdName as thirdName,
            u.lastName as lastName,
            u.role as role,
            ms.nameAr as makhdoomStageAr,
            ms.nameEn as makhdoomStageEn,
            my.nameAr as makhdoomYearAr,
            my.nameEn as makhdoomYearEn,
            ks.nameAr as khademStageAr,
            ks.nameEn as khademStageEn,
            ky.nameAr as khademYearAr,
            ky.nameEn as khademYearEn
        FROM EventAttendee ea
        JOIN User u ON u.id = ea.userId
        LEFT JOIN u.makhdoomProfile mp
        LEFT JOIN mp.educationalStage ms
        LEFT JOIN mp.educationalYear my
        LEFT JOIN u.khademProfile kp
        LEFT JOIN kp.educationalStage ks
        LEFT JOIN kp.educationalYear ky
        WHERE ea.eventId = :eventId
        ORDER BY ea.registeredAt DESC
    """)
    fun findAttendeesByEventId(
        @Param("eventId") eventId: Long,
        pageable: Pageable
    ): Page<EventAttendeeProjection>

    @Query("""
        SELECT 
            ea.id as id,
            se.id as eventId,
            cs.id as serviceId,
            cs.name as serviceName,
            se.name as eventName,
            se.eventDate as eventDate,
            se.startTime as startTime,
            se.endTime as endTime,
            ea.registeredAt as registeredAt
        FROM EventAttendee ea
        JOIN ServiceEvent se ON se.id = ea.eventId
        JOIN ChurchService cs ON cs.id = se.serviceId
        WHERE ea.userId = :userId
          AND (:serviceId IS NULL OR se.serviceId = :serviceId)
        ORDER BY se.eventDate DESC, se.startTime DESC, ea.registeredAt DESC
    """)
    fun findAttendanceHistoryByUserId(
        @Param("userId") userId: UUID,
        @Param("serviceId") serviceId: Long?,
        pageable: Pageable
    ): Page<UserAttendanceHistoryProjection>

    fun countByEventId(eventId: Long): Long

    fun findByEventIdAndUserId(eventId: Long, userId: UUID): EventAttendee?

    @Query("SELECT DISTINCT ea.eventId FROM EventAttendee ea WHERE ea.userId = :userId AND ea.eventId IN :eventIds")
    fun findAttendedEventIdsByUserIdAndEventIdIn(
        @Param("userId") userId: UUID,
        @Param("eventIds") eventIds: Collection<Long>
    ): Set<Long>

    @Modifying
    @Query("DELETE FROM EventAttendee ea WHERE ea.eventId = :eventId AND ea.userId = :userId")
    fun deleteByEventIdAndUserId(@Param("eventId") eventId: Long, @Param("userId") userId: UUID)

    @Query(
        """
            SELECT ea.userId AS userId, ea.eventId AS eventId
            FROM EventAttendee ea
            WHERE ea.eventId IN :eventIds AND ea.userId IN :userIds
        """
    )
    fun findAttendancePairs(
        @Param("eventIds") eventIds: Collection<Long>,
        @Param("userIds") userIds: Collection<UUID>
    ): List<AttendancePairProjection>

    @Query(
        value = """
            SELECT
                u.id AS userId,
                u.code AS code,
                u.firstName AS firstName,
                u.secondName AS secondName,
                u.thirdName AS thirdName,
                u.lastName AS lastName,
                u.role AS role,
                ms.nameAr AS makhdoomStageAr,
                ms.nameEn AS makhdoomStageEn,
                my.nameAr AS makhdoomYearAr,
                my.nameEn AS makhdoomYearEn,
                ks.nameAr AS khademStageAr,
                ks.nameEn AS khademStageEn,
                ky.nameAr AS khademYearAr,
                ky.nameEn AS khademYearEn
            FROM User u
            LEFT JOIN u.makhdoomProfile mp
            LEFT JOIN mp.educationalStage ms
            LEFT JOIN mp.educationalYear my
            LEFT JOIN u.khademProfile kp
            LEFT JOIN kp.educationalStage ks
            LEFT JOIN kp.educationalYear ky
            WHERE u.deleted = false
              AND u.status = :activeStatus
              AND EXISTS (
                  SELECT 1 FROM EventAttendee ea
                  WHERE ea.userId = u.id AND ea.eventId IN :eventIds
              )
              AND (:filterRoles = false OR u.role IN :roles)
              AND (:filterStages = false OR ms.id IN :stageIds OR ks.id IN :stageIds)
              AND (:filterYears = false OR my.id IN :yearIds OR ky.id IN :yearIds)
            ORDER BY u.firstName ASC, u.secondName ASC, u.thirdName ASC, u.lastName ASC, u.id ASC
        """,
        countQuery = """
            SELECT COUNT(u.id)
            FROM User u
            LEFT JOIN u.makhdoomProfile mp
            LEFT JOIN mp.educationalStage ms
            LEFT JOIN mp.educationalYear my
            LEFT JOIN u.khademProfile kp
            LEFT JOIN kp.educationalStage ks
            LEFT JOIN kp.educationalYear ky
            WHERE u.deleted = false
              AND u.status = :activeStatus
              AND EXISTS (
                  SELECT 1 FROM EventAttendee ea
                  WHERE ea.userId = u.id AND ea.eventId IN :eventIds
              )
              AND (:filterRoles = false OR u.role IN :roles)
              AND (:filterStages = false OR ms.id IN :stageIds OR ks.id IN :stageIds)
              AND (:filterYears = false OR my.id IN :yearIds OR ky.id IN :yearIds)
        """
    )
    fun findExportUsersAttendeesOnly(
        @Param("eventIds") eventIds: Collection<Long>,
        @Param("activeStatus") activeStatus: UserStatus,
        @Param("filterRoles") filterRoles: Boolean,
        @Param("roles") roles: Collection<UserRole>,
        @Param("filterStages") filterStages: Boolean,
        @Param("stageIds") stageIds: Collection<Long>,
        @Param("filterYears") filterYears: Boolean,
        @Param("yearIds") yearIds: Collection<Long>,
        pageable: Pageable
    ): Page<AttendanceExportUserProjection>
}


