package org.teEcclesia.identity.repository

import jakarta.persistence.LockModeType
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.teEcclesia.identity.entity.ScheduledNotification
import org.teEcclesia.identity.repository.projection.ScheduledNotificationTargetUserProjection
import org.teEcclesia.identity.repository.projection.ScheduledNotificationUserCountProjection
import java.time.Instant
import java.util.UUID

interface ScheduledNotificationRepository : JpaRepository<ScheduledNotification, Long> {

    fun findAllByOrderByCreatedAtDesc(pageable: Pageable): Page<ScheduledNotification>

    @Query(
        """
            SELECT sn.id
            FROM ScheduledNotification sn
            WHERE sn.active = true
              AND sn.nextRunAt IS NOT NULL
              AND sn.nextRunAt <= :now
            ORDER BY sn.nextRunAt ASC
        """
    )
    fun findDueIds(
        @Param("now") now: Instant,
        pageable: Pageable
    ): Page<Long>

    @Query(
        """
            SELECT MIN(sn.nextRunAt)
            FROM ScheduledNotification sn
            WHERE sn.active = true
              AND sn.nextRunAt IS NOT NULL
        """
    )
    fun findEarliestNextRunAt(): Instant?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT sn FROM ScheduledNotification sn WHERE sn.id = :id")
    fun findByIdForUpdate(@Param("id") id: Long): ScheduledNotification?

    @Query(
        """
            SELECT sn.id AS id, SIZE(sn.targetUserIds) AS userCount
            FROM ScheduledNotification sn
            WHERE sn.id IN :ids
        """
    )
    fun findTargetUserCountsByIds(
        @Param("ids") ids: Collection<Long>
    ): List<ScheduledNotificationUserCountProjection>

    @Query(
        """
            SELECT
                u.id AS id,
                u.firstName AS firstName,
                u.secondName AS secondName,
                u.thirdName AS thirdName,
                u.lastName AS lastName,
                u.role AS role,
                u.code AS code,
                u.imageUrl AS imageUrl,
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
            WHERE u.id IN :userIds
            ORDER BY u.firstName ASC, u.secondName ASC, u.lastName ASC
        """
    )
    fun findTargetUserSummariesByIds(
        @Param("userIds") userIds: Collection<UUID>
    ): List<ScheduledNotificationTargetUserProjection>
}
