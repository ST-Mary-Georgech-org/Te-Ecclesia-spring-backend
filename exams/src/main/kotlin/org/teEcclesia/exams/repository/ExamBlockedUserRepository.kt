package org.teEcclesia.exams.repository

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.teEcclesia.exams.entity.ExamBlockedUser
import org.teEcclesia.exams.repository.projection.BlockedUserSummaryProjection
import java.util.UUID

interface ExamBlockedUserRepository : JpaRepository<ExamBlockedUser, Long> {
    @Query(
        """
            SELECT ebu.exam.id
            FROM ExamBlockedUser ebu
            WHERE ebu.exam.id IN :examIds
              AND ebu.user.id = :userId
        """
    )
    fun findBlockedExamIdsByExamIdInAndUserId(
        @Param("examIds") examIds: Collection<Long>,
        @Param("userId") userId: UUID
    ): Set<Long>

    fun existsByExamIdAndUserId(examId: Long, userId: UUID): Boolean

    @Query(
        """
            SELECT
                u.id AS id,
                u.firstName AS firstName,
                u.secondName AS secondName,
                u.thirdName AS thirdName,
                u.lastName AS lastName,
                u.code AS code,
                u.imageUrl AS imageUrl,
                l.name AS deaconsSchoolLevelName,
                y.name AS deaconsSchoolYearName
            FROM ExamBlockedUser ebu
            JOIN ebu.user u
            LEFT JOIN u.deaconsSchoolLevel l
            LEFT JOIN u.deaconsSchoolYear y
            WHERE ebu.exam.id = :examId
            ORDER BY u.firstName ASC, u.secondName ASC, u.lastName ASC
        """
    )
    fun findBlockedUserSummariesByExamId(@Param("examId") examId: Long): List<BlockedUserSummaryProjection>

    @Query(
        """
            SELECT
                u.id AS id,
                u.firstName AS firstName,
                u.secondName AS secondName,
                u.thirdName AS thirdName,
                u.lastName AS lastName,
                u.code AS code,
                u.imageUrl AS imageUrl,
                l.name AS deaconsSchoolLevelName,
                y.name AS deaconsSchoolYearName
            FROM User u
            LEFT JOIN u.deaconsSchoolLevel l
            LEFT JOIN u.deaconsSchoolYear y
            WHERE u.id IN :userIds
            ORDER BY u.firstName ASC, u.secondName ASC, u.lastName ASC
        """
    )
    fun findUserSummariesByIds(@Param("userIds") userIds: Collection<UUID>): List<BlockedUserSummaryProjection>

    @Modifying
    @Query("DELETE FROM ExamBlockedUser ebu WHERE ebu.exam.id = :examId")
    fun deleteByExamId(@Param("examId") examId: Long)
}
