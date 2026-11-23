package org.teEcclesia.exams.repository

import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.teEcclesia.exams.entity.QuestionBank
import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType
import org.teEcclesia.exams.repository.projection.BankInventoryProjection

interface QuestionBankRepository : JpaRepository<QuestionBank, Long> {

    @Query("SELECT q FROM QuestionBank q LEFT JOIN FETCH q.topic WHERE q.id = :id")
    fun findWithTopicById(@Param("id") id: Long): QuestionBank?

    @Query("SELECT q FROM QuestionBank q LEFT JOIN FETCH q.topic WHERE q.id IN :ids")
    fun findWithTopicByIdIn(@Param("ids") ids: Collection<Long>): List<QuestionBank>

    @Query("SELECT q FROM QuestionBank q LEFT JOIN FETCH q.topic WHERE q.level.id = :levelId AND q.isActive = true")
    fun findActiveWithTopicByLevelId(@Param("levelId") levelId: Long): List<QuestionBank>

    @Query(
        value = """
            SELECT q FROM QuestionBank q
            LEFT JOIN FETCH q.topic t
            WHERE q.level.id = :levelId
            AND q.isActive = true
            AND (:topicId IS NULL OR q.topic.id = :topicId)
            AND (:questionType IS NULL OR q.questionType = :questionType)
            AND (:difficulty IS NULL OR q.difficulty = :difficulty)
            AND (:searchPattern IS NULL OR LOWER(q.questionText) LIKE :searchPattern)
            ORDER BY q.createdAt DESC, q.id DESC
        """,
        countQuery = """
            SELECT COUNT(q.id) FROM QuestionBank q
            WHERE q.level.id = :levelId
            AND q.isActive = true
            AND (:topicId IS NULL OR q.topic.id = :topicId)
            AND (:questionType IS NULL OR q.questionType = :questionType)
            AND (:difficulty IS NULL OR q.difficulty = :difficulty)
            AND (:searchPattern IS NULL OR LOWER(q.questionText) LIKE :searchPattern)
        """
    )
    fun findBankPage(
        @Param("levelId") levelId: Long,
        @Param("topicId") topicId: Long?,
        @Param("questionType") questionType: QuestionType?,
        @Param("difficulty") difficulty: QuestionDifficulty?,
        @Param("searchPattern") searchPattern: String?,
        pageable: Pageable
    ): Page<QuestionBank>

    @Query("""
        SELECT q.topic.id AS topicId,
               q.questionType AS questionType,
               q.difficulty AS difficulty,
               COUNT(q.id) AS questionCount
        FROM QuestionBank q
        WHERE q.level.id = :levelId
        AND q.isActive = true
        GROUP BY q.topic.id, q.questionType, q.difficulty
    """)
    fun getBankInventory(@Param("levelId") levelId: Long): List<BankInventoryProjection>

    @Modifying
    @Query("UPDATE QuestionBank q SET q.topic = null WHERE q.topic.id = :topicId")
    fun clearTopicReference(@Param("topicId") topicId: Long)
}
