package org.teEcclesia.exams.service

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.teEcclesia.exams.api.dto.request.DirectGradeEntryRequest
import org.teEcclesia.exams.api.dto.request.SaveDirectGradesRequest
import org.teEcclesia.exams.api.dto.response.SaveDirectGradesResponse
import org.teEcclesia.exams.entity.Exam
import org.teEcclesia.exams.entity.ExamAttempt
import org.teEcclesia.exams.entity.ExamGradingLog
import org.teEcclesia.exams.entity.enums.AppFlavor
import org.teEcclesia.exams.entity.enums.AttemptEntrySource
import org.teEcclesia.exams.entity.enums.ExamAttemptStatus
import org.teEcclesia.exams.entity.enums.ExamSubmissionReason
import org.teEcclesia.exams.entity.enums.GradingActionType
import org.teEcclesia.exams.entity.enums.SubmissionGradingStatus
import org.teEcclesia.exams.exception.DirectGradeConflictException
import org.teEcclesia.exams.exception.ExamAttemptNotFoundException
import org.teEcclesia.exams.exception.ExamNotFoundException
import org.teEcclesia.exams.exception.ExamValidationException
import org.teEcclesia.exams.repository.ExamAttemptRepository
import org.teEcclesia.exams.repository.ExamGradingLogRepository
import org.teEcclesia.exams.repository.ExamRepository
import org.teEcclesia.identity.exception.ResourceNotFoundException
import org.teEcclesia.identity.repository.UserRepository
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.util.UUID

@Service
class DirectGradeService(
    private val examRepository: ExamRepository,
    private val examAttemptRepository: ExamAttemptRepository,
    private val examGradingLogRepository: ExamGradingLogRepository,
    private val userRepository: UserRepository
) {

    @Transactional
    fun saveDirectGrades(
        callerId: UUID,
        examId: Long,
        request: SaveDirectGradesRequest
    ): SaveDirectGradesResponse {
        val exam = examRepository.findDetailedById(examId) ?: throw ExamNotFoundException()
        validateEntries(exam, request.entries)

        val studentIds = request.entries.map { it.studentId }
        if (examAttemptRepository.countUsersByIdIn(studentIds) != studentIds.size.toLong()) {
            throw ResourceNotFoundException("error.user.not_found")
        }

        val existingAttemptsByUserId = examAttemptRepository
            .findByExamIdAndUserIdInAndArchivedAtIsNull(examId, studentIds)
            .associateBy { it.user.id }

        val callerRef = userRepository.getReferenceById(callerId)
        val now = Instant.now()
        val attemptsToSave = mutableListOf<ExamAttempt>()
        val previousStates = mutableListOf<Pair<BigDecimal?, BigDecimal?>>()

        var gradedCount = 0
        var absentCount = 0

        for (entry in request.entries) {
            val existingAttempt = existingAttemptsByUserId[entry.studentId]
            if (existingAttempt != null && existingAttempt.entrySource == AttemptEntrySource.ONLINE_SUBMISSION) {
                throw DirectGradeConflictException("error.exam.student_already_submitted_online")
            }

            val normalizedNotes = entry.notes?.trim()?.ifEmpty { null }
            val effectiveScore = if (entry.absent) {
                absentCount++
                null
            } else {
                gradedCount++
                entry.score?.setScale(2, RoundingMode.HALF_UP)
            }

            previousStates.add(existingAttempt?.maxPossibleScore to existingAttempt?.totalScore)

            val updatedAttempt = if (existingAttempt == null) {
                ExamAttempt(
                    exam = exam,
                    user = userRepository.getReferenceById(entry.studentId),
                    attemptStatus = ExamAttemptStatus.SUBMITTED,
                    appFlavor = AppFlavor.ADULTS,
                    startedAt = now,
                    submittedAt = now,
                    gradingStatus = SubmissionGradingStatus.FULLY_GRADED,
                    rawBasePointsSum = exam.totalScore,
                    maxPossibleScore = exam.totalScore,
                    autoGradedScore = BigDecimal.ZERO,
                    manualGradedScore = effectiveScore,
                    totalScore = effectiveScore,
                    gradedBy = callerRef,
                    gradedAt = now,
                    submissionReason = ExamSubmissionReason.NORMAL,
                    entrySource = AttemptEntrySource.DIRECT_GRADE,
                    graderNotes = normalizedNotes,
                    absentMarkedAt = if (entry.absent) now else null
                )
            } else {
                existingAttempt.copy(
                    attemptStatus = ExamAttemptStatus.SUBMITTED,
                    submittedAt = existingAttempt.submittedAt ?: now,
                    gradingStatus = SubmissionGradingStatus.FULLY_GRADED,
                    rawBasePointsSum = exam.totalScore,
                    maxPossibleScore = exam.totalScore,
                    manualGradedScore = effectiveScore,
                    totalScore = effectiveScore,
                    gradedBy = callerRef,
                    gradedAt = now,
                    graderNotes = normalizedNotes,
                    absentMarkedAt = if (entry.absent) (existingAttempt.absentMarkedAt ?: now) else null
                )
            }
            attemptsToSave.add(updatedAttempt)
        }

        val savedAttempts = examAttemptRepository.saveAll(attemptsToSave)
        val logsToSave = savedAttempts.mapIndexed { index, savedAttempt ->
            val (prevMax, prevTotal) = previousStates[index]
            ExamGradingLog(
                attempt = savedAttempt,
                actionType = GradingActionType.MANUAL_GRADE,
                actor = callerRef,
                previousMaxScore = prevMax,
                newMaxScore = savedAttempt.maxPossibleScore,
                previousTotalScore = prevTotal,
                newTotalScore = savedAttempt.totalScore,
                createdAt = now
            )
        }
        examGradingLogRepository.saveAll(logsToSave)

        return SaveDirectGradesResponse(
            examId = examId,
            savedCount = savedAttempts.size,
            gradedCount = gradedCount,
            absentCount = absentCount
        )
    }

    @Transactional
    fun deleteDirectGrade(
        callerId: UUID,
        examId: Long,
        studentId: UUID
    ) {
        if (!examRepository.existsById(examId)) {
            throw ExamNotFoundException()
        }
        val attempt = examAttemptRepository.findByExamIdAndUserIdAndArchivedAtIsNull(examId, studentId)
            ?: throw ExamAttemptNotFoundException()
        if (attempt.entrySource != AttemptEntrySource.DIRECT_GRADE) {
            throw DirectGradeConflictException("error.exam.cannot_delete_online_attempt")
        }

        val now = Instant.now()
        val callerRef = userRepository.getReferenceById(callerId)
        val archivedAttempt = examAttemptRepository.save(
            attempt.copy(
                archivedAt = now,
                archivedBy = callerRef
            )
        )
        examGradingLogRepository.save(
            ExamGradingLog(
                attempt = archivedAttempt,
                actionType = GradingActionType.ARCHIVED,
                actor = callerRef,
                previousMaxScore = archivedAttempt.maxPossibleScore,
                newMaxScore = archivedAttempt.maxPossibleScore,
                previousTotalScore = archivedAttempt.totalScore,
                newTotalScore = archivedAttempt.totalScore,
                createdAt = now
            )
        )
    }

    private fun validateEntries(exam: Exam, entries: List<DirectGradeEntryRequest>) {
        if (entries.map { it.studentId }.distinct().size != entries.size) {
            throw ExamValidationException("error.exam.duplicate_student_in_request")
        }
        for (entry in entries) {
            if (!entry.absent) {
                val score = entry.score ?: throw ExamValidationException("error.exam.direct_grade_score_required")
                if (score < BigDecimal.ZERO || score > exam.totalScore) {
                    throw ExamValidationException("error.exam.invalid_score_range")
                }
                if (score.scale() > 2) {
                    throw ExamValidationException("error.exam.invalid_score_scale")
                }
            }
        }
    }
}
