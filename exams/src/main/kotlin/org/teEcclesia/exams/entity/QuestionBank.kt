package org.teEcclesia.exams.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import org.hibernate.annotations.BatchSize
import org.hibernate.envers.Audited
import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType
import org.teEcclesia.identity.entity.User
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolLevel
import java.math.BigDecimal
import java.time.Instant

@Audited
@Entity
@BatchSize(size = 50)
@Table(
    name = "question_bank",
    schema = "exams",
    indexes = [
        Index(
            name = "idx_qbank_pool",
            columnList = "level_id, is_active, question_type, difficulty, topic_id"
        ),
        Index(
            name = "idx_qbank_root",
            columnList = "root_question_id"
        ),
        Index(
            name = "idx_qbank_lesson",
            columnList = "lesson_id"
        )
    ]
)
data class QuestionBank(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "level_id", nullable = false)
    val level: DeaconsSchoolLevel,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "topic_id", nullable = true)
    val topic: QuestionTopic? = null,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lesson_id", nullable = true)
    val lesson: QuestionTopicLesson? = null,

    @Enumerated(EnumType.STRING)
    @Column(name = "question_type", nullable = false, length = 32)
    val questionType: QuestionType,

    @Enumerated(EnumType.STRING)
    @Column(name = "difficulty", nullable = false, length = 16)
    val difficulty: QuestionDifficulty,

    @Column(name = "question_text", columnDefinition = "TEXT", nullable = false)
    val questionText: String,

    @Column(name = "base_points", precision = 6, scale = 2, nullable = false)
    val basePoints: BigDecimal = BigDecimal.ONE,

    @Column(columnDefinition = "TEXT", nullable = true)
    val hint: String? = null,

    @Column(name = "image_url", length = 512, nullable = true)
    val imageUrl: String? = null,

    @Column(name = "is_auto_graded", nullable = false)
    val isAutoGraded: Boolean = false,

    @Column(name = "shuffle_options", nullable = false)
    val shuffleOptions: Boolean = false,

    @Column(name = "allow_partial_credit", nullable = false)
    val allowPartialCredit: Boolean = false,

    @Column(name = "correct_boolean", nullable = true)
    val correctBoolean: Boolean? = null,

    @Column(name = "case_sensitive", nullable = false)
    val caseSensitive: Boolean = false,

    @Column(name = "normalize_arabic", nullable = false)
    val normalizeArabic: Boolean = true,

    @Column(name = "normalize_coptic_diacritics", nullable = false, columnDefinition = "boolean default true")
    val normalizeCopticDiacritics: Boolean = true,

    @Column(name = "allowed_file_types", length = 128, nullable = true)
    val allowedFileTypes: String? = null,

    @Column(name = "max_audio_duration_seconds", nullable = true)
    val maxAudioDurationSeconds: Int? = null,

    @Column(name = "is_active", nullable = false)
    val isActive: Boolean = true,

    @Column(name = "version", nullable = false)
    val version: Int = 1,

    @Column(name = "root_question_id", nullable = true)
    val rootQuestionId: Long? = null,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_id", nullable = false)
    val createdBy: User,

    @Column(name = "created_at", nullable = false)
    val createdAt: Instant = Instant.now(),

    @Column(name = "updated_at", nullable = false)
    val updatedAt: Instant = Instant.now()
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is QuestionBank) return false
        return id != 0L && id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}
