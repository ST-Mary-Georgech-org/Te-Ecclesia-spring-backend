package org.teEcclesia.materials.repository

import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.teEcclesia.identity.entity.enums.UserRole
import org.teEcclesia.identity.entity.enums.UserStatus
import org.teEcclesia.materials.entity.Material
import org.teEcclesia.materials.entity.enums.MaterialAttachmentType
import org.teEcclesia.materials.entity.enums.MaterialStatus
import org.teEcclesia.materials.repository.projection.AdminMaterialRowProjection
import org.teEcclesia.materials.repository.projection.MaterialStudentRowProjection
import org.teEcclesia.materials.repository.projection.MaterialTargetYearProjection
import org.teEcclesia.materials.repository.projection.StudentMaterialProgressRowProjection
import org.teEcclesia.materials.repository.projection.StudentMaterialRowProjection
import java.time.Instant
import java.util.UUID

interface MaterialRepository : JpaRepository<Material, Long> {

    @Query("SELECT m.level.id FROM Material m WHERE m.id = :id")
    fun findLevelIdById(@Param("id") id: Long): Long?

    @Query("SELECT l.id FROM DeaconsSchoolLevel l")
    fun findAllDeaconsSchoolLevelIds(): List<Long>

    @Query("""
        SELECT DISTINCT m
        FROM Material m
        JOIN FETCH m.level
        LEFT JOIN FETCH m.topic
        LEFT JOIN FETCH m.lesson
        LEFT JOIN FETCH m.linkedExam
        LEFT JOIN FETCH m.targetYears
        WHERE m.id = :id
    """)
    fun findWithDetailsById(@Param("id") id: Long): Material?

    @Query(
        value = """
            SELECT m.id AS id,
                   m.title AS title,
                   m.description AS description,
                   l.id AS levelId,
                   l.name AS levelName,
                   t.id AS topicId,
                   t.name AS topicName,
                   ls.id AS lessonId,
                   ls.title AS lessonName,
                   e.id AS linkedExamId,
                   e.title AS linkedExamTitle,
                   m.status AS status,
                   m.pinnedByAdmin AS pinnedByAdmin,
                   m.scheduledPublishAt AS scheduledPublishAt,
                   m.publishedAt AS publishedAt,
                   m.archivedAt AS archivedAt,
                   m.notifyOnPublish AS notifyOnPublish,
                   m.createdAt AS createdAt,
                   m.updatedAt AS updatedAt
            FROM Material m
            JOIN m.level l
            LEFT JOIN m.topic t
            LEFT JOIN m.lesson ls
            LEFT JOIN m.linkedExam e
            WHERE l.id = :levelId
            AND (:status IS NULL OR m.status = :status)
            AND (:topicId IS NULL OR t.id = :topicId)
            AND (
                :searchPattern IS NULL
                OR LOWER(m.title) LIKE :searchPattern
                OR LOWER(COALESCE(m.description, '')) LIKE :searchPattern
            )
            ORDER BY m.pinnedByAdmin DESC, m.createdAt DESC
        """,
        countQuery = """
            SELECT COUNT(m.id)
            FROM Material m
            WHERE m.level.id = :levelId
            AND (:status IS NULL OR m.status = :status)
            AND (:topicId IS NULL OR m.topic.id = :topicId)
            AND (
                :searchPattern IS NULL
                OR LOWER(m.title) LIKE :searchPattern
                OR LOWER(COALESCE(m.description, '')) LIKE :searchPattern
            )
        """
    )
    fun findAdminMaterialsPage(
        @Param("levelId") levelId: Long,
        @Param("status") status: MaterialStatus?,
        @Param("topicId") topicId: Long?,
        @Param("searchPattern") searchPattern: String?,
        pageable: Pageable
    ): Page<AdminMaterialRowProjection>

    @Query("""
        SELECT m.id AS materialId, y.id AS yearId, y.name AS yearName
        FROM Material m
        JOIN m.targetYears y
        WHERE m.id IN :materialIds
        ORDER BY y.name ASC
    """)
    fun findTargetYearsByMaterialIds(
        @Param("materialIds") materialIds: Collection<Long>
    ): List<MaterialTargetYearProjection>

    @Query(
        value = """
            SELECT m.id AS id,
                   m.title AS title,
                   m.description AS description,
                   l.id AS levelId,
                   l.name AS levelName,
                   t.id AS topicId,
                   t.name AS topicName,
                   ls.id AS lessonId,
                   ls.title AS lessonName,
                   e.id AS linkedExamId,
                   e.title AS linkedExamTitle,
                   m.pinnedByAdmin AS pinnedByAdmin,
                   m.publishedAt AS publishedAt,
                   s.studiedAt AS studiedAt,
                   s.bookmarkedAt AS bookmarkedAt,
                   s.openCount AS openCount
            FROM Material m
            JOIN m.level l
            LEFT JOIN m.topic t
            LEFT JOIN m.lesson ls
            LEFT JOIN m.linkedExam e
            LEFT JOIN MaterialStudentState s ON s.material.id = m.id AND s.userId = :userId
            WHERE l.id IN :levelIds
            AND m.status = :publishedStatus
            AND (
                :yearId IS NULL
                OR SIZE(m.targetYears) = 0
                OR EXISTS (SELECT 1 FROM m.targetYears ty WHERE ty.id = :yearId)
            )
            AND (:topicId IS NULL OR t.id = :topicId)
            AND (:lessonId IS NULL OR ls.id = :lessonId)
            AND (
                :attachmentType IS NULL
                OR EXISTS (
                    SELECT 1 FROM MaterialAttachment a
                    WHERE a.material.id = m.id AND a.attachmentType = :attachmentType
                )
            )
            AND (:bookmarkedOnly = false OR s.bookmarkedAt IS NOT NULL)
            AND (
                :studiedFilter IS NULL
                OR (:studiedFilter = true AND s.studiedAt IS NOT NULL)
                OR (:studiedFilter = false AND s.studiedAt IS NULL)
            )
            AND (
                :searchPattern IS NULL
                OR LOWER(m.title) LIKE :searchPattern
                OR LOWER(COALESCE(m.description, '')) LIKE :searchPattern
            )
            ORDER BY
                (CASE WHEN s.bookmarkedAt IS NOT NULL THEN 0 ELSE 1 END) ASC,
                m.pinnedByAdmin DESC,
                m.publishedAt DESC,
                m.id DESC
        """,
        countQuery = """
            SELECT COUNT(m.id)
            FROM Material m
            LEFT JOIN MaterialStudentState s ON s.material.id = m.id AND s.userId = :userId
            WHERE m.level.id IN :levelIds
            AND m.status = :publishedStatus
            AND (
                :yearId IS NULL
                OR SIZE(m.targetYears) = 0
                OR EXISTS (SELECT 1 FROM m.targetYears ty WHERE ty.id = :yearId)
            )
            AND (:topicId IS NULL OR m.topic.id = :topicId)
            AND (:lessonId IS NULL OR m.lesson.id = :lessonId)
            AND (
                :attachmentType IS NULL
                OR EXISTS (
                    SELECT 1 FROM MaterialAttachment a
                    WHERE a.material.id = m.id AND a.attachmentType = :attachmentType
                )
            )
            AND (:bookmarkedOnly = false OR s.bookmarkedAt IS NOT NULL)
            AND (
                :studiedFilter IS NULL
                OR (:studiedFilter = true AND s.studiedAt IS NOT NULL)
                OR (:studiedFilter = false AND s.studiedAt IS NULL)
            )
            AND (
                :searchPattern IS NULL
                OR LOWER(m.title) LIKE :searchPattern
                OR LOWER(COALESCE(m.description, '')) LIKE :searchPattern
            )
        """
    )
    fun findPublishedForStudentPage(
        @Param("userId") userId: UUID,
        @Param("levelIds") levelIds: Collection<Long>,
        @Param("publishedStatus") publishedStatus: MaterialStatus,
        @Param("yearId") yearId: Long?,
        @Param("topicId") topicId: Long?,
        @Param("lessonId") lessonId: Long?,
        @Param("attachmentType") attachmentType: MaterialAttachmentType?,
        @Param("bookmarkedOnly") bookmarkedOnly: Boolean,
        @Param("studiedFilter") studiedFilter: Boolean?,
        @Param("searchPattern") searchPattern: String?,
        pageable: Pageable
    ): Page<StudentMaterialRowProjection>

    @Query("""
        SELECT m.id AS materialId,
               t.id AS topicId,
               t.name AS topicName,
               s.studiedAt AS studiedAt
        FROM Material m
        LEFT JOIN m.topic t
        LEFT JOIN MaterialStudentState s ON s.material.id = m.id AND s.userId = :userId
        WHERE m.level.id IN :levelIds
        AND m.status = :publishedStatus
        AND (
            :yearId IS NULL
            OR SIZE(m.targetYears) = 0
            OR EXISTS (SELECT 1 FROM m.targetYears ty WHERE ty.id = :yearId)
        )
    """)
    fun findStudentProgressStats(
        @Param("userId") userId: UUID,
        @Param("levelIds") levelIds: Collection<Long>,
        @Param("publishedStatus") publishedStatus: MaterialStatus,
        @Param("yearId") yearId: Long?
    ): List<StudentMaterialProgressRowProjection>

    @Query("""
        SELECT m
        FROM Material m
        JOIN FETCH m.level
        WHERE m.status = :scheduledStatus
        AND m.scheduledPublishAt IS NOT NULL
        AND m.scheduledPublishAt <= :now
        ORDER BY m.scheduledPublishAt ASC
    """)
    fun findDueScheduledMaterials(
        @Param("scheduledStatus") scheduledStatus: MaterialStatus,
        @Param("now") now: Instant,
        pageable: Pageable
    ): Page<Material>

    @Query("""
        SELECT MIN(m.scheduledPublishAt)
        FROM Material m
        WHERE m.status = :scheduledStatus
        AND m.scheduledPublishAt IS NOT NULL
    """)
    fun findEarliestScheduledPublishAt(
        @Param("scheduledStatus") scheduledStatus: MaterialStatus
    ): Instant?

    @Query("""
        SELECT u.id
        FROM User u
        WHERE u.deleted = false
        AND u.status = :approvedStatus
        AND u.role = :studentRole
        AND u.deaconsSchoolLevel.id = :levelId
        AND (:hasTargetYears = false OR u.deaconsSchoolYear.id IN :targetYearIds)
        AND EXISTS (
            SELECT 1 FROM DeaconsSchoolRecord r
            WHERE r.user.id = u.id AND r.enrolled = true
        )
    """)
    fun findEligibleStudentIds(
        @Param("levelId") levelId: Long,
        @Param("hasTargetYears") hasTargetYears: Boolean,
        @Param("targetYearIds") targetYearIds: Collection<Long>,
        @Param("approvedStatus") approvedStatus: UserStatus,
        @Param("studentRole") studentRole: UserRole
    ): List<UUID>

    @Query("""
        SELECT COUNT(u.id)
        FROM User u
        WHERE u.deleted = false
        AND u.status = :approvedStatus
        AND u.role = :studentRole
        AND u.deaconsSchoolLevel.id = :levelId
        AND (:hasTargetYears = false OR u.deaconsSchoolYear.id IN :targetYearIds)
        AND EXISTS (
            SELECT 1 FROM DeaconsSchoolRecord r
            WHERE r.user.id = u.id AND r.enrolled = true
        )
    """)
    fun countEligibleStudents(
        @Param("levelId") levelId: Long,
        @Param("hasTargetYears") hasTargetYears: Boolean,
        @Param("targetYearIds") targetYearIds: Collection<Long>,
        @Param("approvedStatus") approvedStatus: UserStatus,
        @Param("studentRole") studentRole: UserRole
    ): Long

    @Query(
        value = """
            SELECT u.id AS userId,
                   u.code AS code,
                   u.displayName AS displayName,
                   u.firstName AS firstName,
                   u.secondName AS secondName,
                   u.thirdName AS thirdName,
                   u.lastName AS lastName,
                   u.imageUrl AS imageUrl,
                   y.id AS yearId,
                   y.name AS yearName,
                   s.firstOpenedAt AS firstOpenedAt,
                   s.lastOpenedAt AS lastOpenedAt,
                   s.openCount AS openCount,
                   s.downloadCount AS downloadCount,
                   s.linkClickCount AS linkClickCount,
                   s.studiedAt AS studiedAt,
                   s.bookmarkedAt AS bookmarkedAt
            FROM User u
            LEFT JOIN u.deaconsSchoolYear y
            LEFT JOIN MaterialStudentState s ON s.material.id = :materialId AND s.userId = u.id
            WHERE u.deleted = false
            AND u.status = :approvedStatus
            AND u.role = :studentRole
            AND u.deaconsSchoolLevel.id = :levelId
            AND (:hasTargetYears = false OR u.deaconsSchoolYear.id IN :targetYearIds)
            AND EXISTS (
                SELECT 1 FROM DeaconsSchoolRecord r
                WHERE r.user.id = u.id AND r.enrolled = true
            )
            AND (:yearIdFilter IS NULL OR y.id = :yearIdFilter)
            AND (
                :searchPattern IS NULL
                OR LOWER(u.displayName) LIKE :searchPattern
                OR LOWER(CONCAT(u.firstName, ' ', u.secondName, ' ', u.thirdName, ' ', u.lastName)) LIKE :searchPattern
                OR LOWER(COALESCE(u.code, '')) LIKE :searchPattern
            )
            AND (
                :statusMode = 0
                OR (:statusMode = 1 AND COALESCE(s.openCount, 0) > 0)
                OR (:statusMode = 2 AND COALESCE(s.openCount, 0) = 0)
                OR (:statusMode = 3 AND s.studiedAt IS NOT NULL)
                OR (:statusMode = 4 AND s.bookmarkedAt IS NOT NULL)
            )
            ORDER BY u.displayName ASC
        """,
        countQuery = """
            SELECT COUNT(u.id)
            FROM User u
            LEFT JOIN u.deaconsSchoolYear y
            LEFT JOIN MaterialStudentState s ON s.material.id = :materialId AND s.userId = u.id
            WHERE u.deleted = false
            AND u.status = :approvedStatus
            AND u.role = :studentRole
            AND u.deaconsSchoolLevel.id = :levelId
            AND (:hasTargetYears = false OR u.deaconsSchoolYear.id IN :targetYearIds)
            AND EXISTS (
                SELECT 1 FROM DeaconsSchoolRecord r
                WHERE r.user.id = u.id AND r.enrolled = true
            )
            AND (:yearIdFilter IS NULL OR y.id = :yearIdFilter)
            AND (
                :searchPattern IS NULL
                OR LOWER(u.displayName) LIKE :searchPattern
                OR LOWER(CONCAT(u.firstName, ' ', u.secondName, ' ', u.thirdName, ' ', u.lastName)) LIKE :searchPattern
                OR LOWER(COALESCE(u.code, '')) LIKE :searchPattern
            )
            AND (
                :statusMode = 0
                OR (:statusMode = 1 AND COALESCE(s.openCount, 0) > 0)
                OR (:statusMode = 2 AND COALESCE(s.openCount, 0) = 0)
                OR (:statusMode = 3 AND s.studiedAt IS NOT NULL)
                OR (:statusMode = 4 AND s.bookmarkedAt IS NOT NULL)
            )
        """
    )
    fun findEligibleStudentsPage(
        @Param("materialId") materialId: Long,
        @Param("levelId") levelId: Long,
        @Param("hasTargetYears") hasTargetYears: Boolean,
        @Param("targetYearIds") targetYearIds: Collection<Long>,
        @Param("approvedStatus") approvedStatus: UserStatus,
        @Param("studentRole") studentRole: UserRole,
        @Param("yearIdFilter") yearIdFilter: Long?,
        @Param("statusMode") statusMode: Int,
        @Param("searchPattern") searchPattern: String?,
        pageable: Pageable
    ): Page<MaterialStudentRowProjection>

    @Query("""
        SELECT m.id
        FROM Material m
        WHERE m.id IN :materialIds
        AND m.status = :publishedStatus
    """)
    fun findActivePublishedMaterialIds(
        @Param("materialIds") materialIds: Collection<Long>,
        @Param("publishedStatus") publishedStatus: MaterialStatus
    ): List<Long>
}
