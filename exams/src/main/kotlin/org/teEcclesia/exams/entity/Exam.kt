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
import jakarta.persistence.JoinTable
import jakarta.persistence.ManyToMany
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import org.hibernate.annotations.BatchSize
import org.hibernate.envers.Audited
import org.teEcclesia.exams.entity.enums.ExamType
import org.teEcclesia.exams.entity.enums.ResultVisibilityMode
import org.teEcclesia.identity.entity.User
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolLevel
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolYear
import java.math.BigDecimal
import java.time.Instant

@Audited
@Entity
@BatchSize(size = 30)
@Table(
    name = "exams",
    schema = "exams",
    indexes = [
        Index(name = "idx_exams_level_created", columnList = "level_id, created_at")
    ]
)
data class Exam(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @Column(nullable = false)
    val title: String,

    @Column(columnDefinition = "TEXT", nullable = true)
    val description: String? = null,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "level_id", nullable = false)
    val level: DeaconsSchoolLevel,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "default_topic_id", nullable = true)
    val defaultTopic: QuestionTopic? = null,

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
        name = "exam_target_years",
        schema = "exams",
        joinColumns = [JoinColumn(name = "exam_id")],
        inverseJoinColumns = [JoinColumn(name = "year_id")]
    )
    val targetYears: Set<DeaconsSchoolYear> = emptySet(),

    @Column(name = "total_score", precision = 8, scale = 2, nullable = false)
    val totalScore: BigDecimal = BigDecimal("10.00"),

    @Column(name = "shuffle_questions", nullable = false)
    val shuffleQuestions: Boolean = false,

    @Column(name = "start_at", nullable = false)
    val startAt: Instant,

    @Column(name = "end_at", nullable = false)
    val endAt: Instant,

    @Column(name = "created_at", nullable = false)
    val createdAt: Instant = Instant.now(),

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_id", nullable = false)
    val createdBy: User,

    @Column(name = "min_attendance_percentage", nullable = true)
    val minAttendancePercentage: Int? = null,

    @Enumerated(EnumType.STRING)
    @Column(name = "exam_type", nullable = false, length = 32, columnDefinition = "varchar(32) default 'ONLINE'")
    val examType: ExamType = ExamType.ONLINE,

    @Column(name = "passing_score", precision = 8, scale = 2, nullable = true)
    val passingScore: BigDecimal? = null,

    @Column(name = "results_published_at", nullable = true)
    val resultsPublishedAt: Instant? = null,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "results_published_by_id", nullable = true)
    val resultsPublishedBy: User? = null,

    @Enumerated(EnumType.STRING)
    @Column(name = "result_visibility_mode", nullable = false, length = 32, columnDefinition = "varchar(32) default 'SCORE_ONLY'")
    val resultVisibilityMode: ResultVisibilityMode = ResultVisibilityMode.SCORE_ONLY,

    @Column(name = "show_correct_answers", nullable = false, columnDefinition = "boolean default false")
    val showCorrectAnswers: Boolean = false,

    @Column(name = "show_question_points", nullable = false, columnDefinition = "boolean default false")
    val showQuestionPoints: Boolean = false,

    @Column(name = "duration_minutes", nullable = true)
    val durationMinutes: Int? = null,

    @Column(name = "resource_url", length = 2048, nullable = true)
    val resourceUrl: String? = null,

    @Column(name = "resource_label", length = 255, nullable = true)
    val resourceLabel: String? = null
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Exam) return false
        return id != 0L && id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}
