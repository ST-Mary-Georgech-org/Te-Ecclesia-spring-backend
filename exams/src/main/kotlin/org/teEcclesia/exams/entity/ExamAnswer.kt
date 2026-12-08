package org.teEcclesia.exams.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import org.hibernate.annotations.BatchSize
import org.hibernate.envers.Audited
import org.teEcclesia.exams.entity.enums.AnswerGradingStatus
import java.math.BigDecimal

@Audited
@Entity
@BatchSize(size = 50)
@Table(
    name = "exam_answers",
    schema = "exams",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_attempt_attempt_question", columnNames = ["attempt_id", "attempt_question_id"])
    ]
)
data class ExamAnswer(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "attempt_id", nullable = false)
    val attempt: ExamAttempt,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "attempt_question_id", nullable = false)
    val attemptQuestion: ExamAttemptQuestion,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "question_id", nullable = false)
    val question: QuestionBank,

    @Column(name = "answer_text", columnDefinition = "TEXT", nullable = true)
    val answerText: String? = null,

    @Column(name = "selected_boolean", nullable = true)
    val selectedBoolean: Boolean? = null,

    @Column(name = "file_url", length = 512, nullable = true)
    val fileUrl: String? = null,

    @Column(name = "file_name", length = 255, nullable = true)
    val fileName: String? = null,

    @Column(name = "file_mime_type", length = 100, nullable = true)
    val fileMimeType: String? = null,

    @Column(name = "file_size_bytes", nullable = true)
    val fileSizeBytes: Long? = null,

    @Column(name = "audio_duration_seconds", nullable = true)
    val audioDurationSeconds: Int? = null,

    @Enumerated(EnumType.STRING)
    @Column(name = "grading_status", nullable = false, length = 32)
    val gradingStatus: AnswerGradingStatus,

    @Column(name = "is_correct", nullable = true)
    val isCorrect: Boolean? = null,

    @Column(name = "earned_points", precision = 8, scale = 2, nullable = true)
    val earnedPoints: BigDecimal? = null,

    @Column(name = "grader_feedback", columnDefinition = "TEXT", nullable = true)
    val graderFeedback: String? = null
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ExamAnswer) return false
        return id != 0L && id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}
