package org.teEcclesia.exams.repository

import org.springframework.data.jpa.repository.EntityGraph
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.teEcclesia.exams.entity.ExamBlueprintRule
import org.teEcclesia.exams.repository.projection.ExamCountProjection

interface ExamBlueprintRuleRepository : JpaRepository<ExamBlueprintRule, Long> {

    @EntityGraph(attributePaths = ["topic", "lessons"])
    fun findByExamIdOrderByDisplayOrderAsc(examId: Long): List<ExamBlueprintRule>

    fun existsByTopicId(topicId: Long): Boolean

    @Query("""
        SELECT CASE WHEN COUNT(r) > 0 THEN true ELSE false END
        FROM ExamBlueprintRule r
        JOIN r.lessons l
        WHERE l.id = :lessonId
    """)
    fun existsByLessonId(@Param("lessonId") lessonId: Long): Boolean

    @Query("""
        SELECT r.exam.id AS examId, COALESCE(SUM(r.questionCount), 0L) AS countValue
        FROM ExamBlueprintRule r
        WHERE r.exam.id IN :examIds
        GROUP BY r.exam.id
    """)
    fun sumRuleQuestionCountsByExamIds(@Param("examIds") examIds: Collection<Long>): List<ExamCountProjection>

    @Modifying
    @Query("UPDATE ExamBlueprintRule r SET r.topic = null WHERE r.topic.id = :topicId")
    fun clearTopicReference(@Param("topicId") topicId: Long)

    @Modifying
    @Query(
        value = "DELETE FROM exams.exam_blueprint_rule_lessons WHERE lesson_id = :lessonId",
        nativeQuery = true
    )
    fun deleteLessonLinksByLessonId(@Param("lessonId") lessonId: Long)

    @Modifying
    @Query(
        value = "DELETE FROM exams.exam_blueprint_rule_lessons WHERE lesson_id IN (SELECT id FROM exams.question_topic_lessons WHERE topic_id = :topicId)",
        nativeQuery = true
    )
    fun deleteLessonLinksByTopicId(@Param("topicId") topicId: Long)

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
        value = "DELETE FROM exams.exam_blueprint_rule_lessons WHERE rule_id IN (SELECT id FROM exams.exam_blueprint_rules WHERE exam_id = :examId)",
        nativeQuery = true
    )
    fun deleteLessonLinksByExamId(@Param("examId") examId: Long)

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM ExamBlueprintRule r WHERE r.exam.id = :examId")
    fun deleteByExamId(@Param("examId") examId: Long)
}
