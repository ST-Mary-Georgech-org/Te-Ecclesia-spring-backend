package org.teEcclesia.exams.repository

import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.EntityGraph
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.teEcclesia.exams.entity.Exam
import org.teEcclesia.exams.entity.enums.ExamType
import org.teEcclesia.exams.repository.projection.AdminExamSummaryProjection
import org.teEcclesia.exams.repository.projection.DeaconsSchoolLevelExamCountProjection
import org.teEcclesia.exams.repository.projection.ExamTargetYearProjection
import java.util.UUID

interface ExamRepository : JpaRepository<Exam, Long> {

    @Query(
        value = """
            SELECT l.id AS id, l.name AS name, COUNT(e.id) AS examCount
            FROM DeaconsSchoolLevel l
            LEFT JOIN Exam e ON e.level.id = l.id
            GROUP BY l.id, l.name
            ORDER BY l.name ASC
        """,
        countQuery = "SELECT COUNT(l.id) FROM DeaconsSchoolLevel l"
    )
    fun findLevelsWithExamCount(pageable: Pageable): Page<DeaconsSchoolLevelExamCountProjection>

    @Query(
        value = """
            SELECT l.id AS id, l.name AS name, COUNT(e.id) AS examCount
            FROM DeaconsSchoolLevel l
            LEFT JOIN Exam e ON e.level.id = l.id
            WHERE l.id IN :levelIds
            GROUP BY l.id, l.name
            ORDER BY l.name ASC
        """,
        countQuery = "SELECT COUNT(l.id) FROM DeaconsSchoolLevel l WHERE l.id IN :levelIds"
    )
    fun findLevelsWithExamCountByLevelIds(
        @Param("levelIds") levelIds: Collection<Long>,
        pageable: Pageable
    ): Page<DeaconsSchoolLevelExamCountProjection>

    @Query("SELECT e.level.id FROM Exam e WHERE e.id = :id")
    fun findLevelIdById(@Param("id") id: Long): Long?

    @Query(
        value = """
            SELECT e.id AS id,
                   e.title AS title,
                   e.description AS description,
                   e.totalScore AS totalScore,
                   e.passingScore AS passingScore,
                   e.examType AS examType,
                   t.id AS defaultTopicId,
                   t.name AS defaultTopicName,
                   e.shuffleQuestions AS shuffleQuestions,
                   e.showQuestionPoints AS showQuestionPoints,
                   e.startAt AS startAt,
                   e.endAt AS endAt,
                   e.durationMinutes AS durationMinutes,
                   e.resourceUrl AS resourceUrl,
                   e.resourceLabel AS resourceLabel,
                   e.resultsPublishedAt AS resultsPublishedAt
            FROM Exam e
            LEFT JOIN e.defaultTopic t
            WHERE e.level.id = :levelId
            ORDER BY e.createdAt DESC
        """,
        countQuery = "SELECT COUNT(e.id) FROM Exam e WHERE e.level.id = :levelId"
    )
    fun findSummariesByLevelId(@Param("levelId") levelId: Long, pageable: Pageable): Page<AdminExamSummaryProjection>

    @Query("""
        SELECT DISTINCT e FROM Exam e
        LEFT JOIN e.targetYears y
        WHERE (
            (e.level.id = :levelId AND y.id = :yearId AND (e.examType = :onlineType OR e.resultsPublishedAt IS NOT NULL))
            OR (
                e.examType = :directType
                AND e.resultsPublishedAt IS NOT NULL
                AND EXISTS (
                    SELECT 1 FROM ExamAttempt a
                    WHERE a.exam.id = e.id AND a.user.id = :studentId AND a.archivedAt IS NULL
                )
            )
        )
        ORDER BY e.startAt DESC
    """)
    fun findExamsForStudent(
        @Param("levelId") levelId: Long,
        @Param("yearId") yearId: Long,
        @Param("studentId") studentId: UUID,
        @Param("onlineType") onlineType: ExamType,
        @Param("directType") directType: ExamType,
        pageable: Pageable
    ): Page<Exam>

    @Query("""
        SELECT e.id AS examId, y.id AS yearId
        FROM Exam e
        JOIN e.targetYears y
        WHERE e.id IN :examIds
    """)
    fun findTargetYearIdsByExamIds(@Param("examIds") examIds: Collection<Long>): List<ExamTargetYearProjection>

    @EntityGraph(attributePaths = ["targetYears", "level", "defaultTopic"])
    @Query("SELECT e FROM Exam e WHERE e.id = :id")
    fun findDetailedById(@Param("id") id: Long): Exam?

    @Modifying
    @Query("UPDATE Exam e SET e.defaultTopic = null WHERE e.defaultTopic.id = :topicId")
    fun clearDefaultTopicReference(@Param("topicId") topicId: Long)
}
