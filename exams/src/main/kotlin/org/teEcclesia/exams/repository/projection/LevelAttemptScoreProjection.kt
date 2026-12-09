package org.teEcclesia.exams.repository.projection

import org.teEcclesia.exams.entity.enums.ExamAttemptStatus
import org.teEcclesia.exams.entity.enums.SubmissionGradingStatus
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

interface LevelAttemptScoreProjection {
    fun getExamId(): Long
    fun getStudentId(): UUID
    fun getTotalScore(): BigDecimal?
    fun getMaxPossibleScore(): BigDecimal
    fun getAttemptStatus(): ExamAttemptStatus
    fun getGradingStatus(): SubmissionGradingStatus?
    fun getAbsentMarkedAt(): Instant?
}
