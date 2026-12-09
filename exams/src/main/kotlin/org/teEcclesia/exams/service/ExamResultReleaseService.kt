package org.teEcclesia.exams.service

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.teEcclesia.events.notifications.NotificationDetails
import org.teEcclesia.events.notifications.UserNotificationsEvent
import org.teEcclesia.events.notifications.utils.NotificationMedium
import org.teEcclesia.events.notifications.utils.NotificationType
import org.teEcclesia.events.publisher.TeEcclesiaEventPublisher
import org.teEcclesia.exams.api.dto.request.PublishExamResultsRequest
import org.teEcclesia.exams.api.dto.response.ExamResultReleaseStatusResponse
import org.teEcclesia.exams.entity.enums.ExamAttemptStatus
import org.teEcclesia.exams.entity.enums.ResultVisibilityMode
import org.teEcclesia.exams.entity.enums.SubmissionGradingStatus
import org.teEcclesia.exams.exception.ExamNotFoundException
import org.teEcclesia.exams.exception.ExamValidationException
import org.teEcclesia.exams.repository.ExamAttemptRepository
import org.teEcclesia.exams.repository.ExamRepository
import org.teEcclesia.identity.repository.UserRepository
import java.time.Instant
import java.util.UUID

@Service
class ExamResultReleaseService(
    private val examAuthorizationService: ExamAuthorizationService,
    private val examRepository: ExamRepository,
    private val examAttemptRepository: ExamAttemptRepository,
    private val userRepository: UserRepository,
    private val eventPublisher: TeEcclesiaEventPublisher
) {

    @Transactional
    fun publishResults(
        callerId: UUID,
        examId: Long,
        request: PublishExamResultsRequest
    ): ExamResultReleaseStatusResponse {
        examAuthorizationService.requireExamAccess(callerId, examId)

        if (request.showCorrectAnswers && request.visibilityMode != ResultVisibilityMode.QUESTIONS_AND_FEEDBACK) {
            throw ExamValidationException("error.exam.show_correct_answers_requires_questions_mode")
        }

        val exam = examRepository.findById(examId).orElseThrow { ExamNotFoundException() }
        val now = Instant.now()
        val callerRef = userRepository.getReferenceById(callerId)

        val updatedExam = examRepository.save(
            exam.copy(
                resultsPublishedAt = exam.resultsPublishedAt ?: now,
                resultsPublishedBy = callerRef,
                resultVisibilityMode = request.visibilityMode,
                showCorrectAnswers = request.showCorrectAnswers
            )
        )

        val pendingReviewCount = examAttemptRepository.countByExamIdAndAttemptStatusAndGradingStatusAndArchivedAtIsNull(
            examId = examId,
            attemptStatus = ExamAttemptStatus.SUBMITTED,
            gradingStatus = SubmissionGradingStatus.PENDING_MANUAL_REVIEW
        )

        var notifiedStudentsCount = 0
        if (request.notifyStudents) {
            val studentIds = examAttemptRepository.findGradedStudentIdsByExamId(
                examId = examId,
                submittedStatus = ExamAttemptStatus.SUBMITTED,
                gradingStatuses = listOf(
                    SubmissionGradingStatus.AUTO_GRADED,
                    SubmissionGradingStatus.FULLY_GRADED
                )
            )
            if (studentIds.isNotEmpty()) {
                val dataPayload = mapOf(
                    "action" to "EXAM_RESULT",
                    "examId" to examId.toString(),
                    "examTitle" to updatedExam.title
                )
                val notifications = studentIds.map { studentId ->
                    NotificationDetails(
                        userId = studentId,
                        subject = "تم إعلان نتائج الامتحان",
                        message = "نتيجتك في امتحان \"${updatedExam.title}\" متاحة الآن.",
                        type = NotificationType.SYSTEM,
                        medium = NotificationMedium.PUSH,
                        dataPayload = dataPayload
                    )
                }
                eventPublisher.publish(UserNotificationsEvent(notifications))
                notifiedStudentsCount = studentIds.size
            }
        }

        return ExamResultReleaseStatusResponse(
            examId = updatedExam.id,
            resultsPublishedAt = updatedExam.resultsPublishedAt,
            resultVisibilityMode = updatedExam.resultVisibilityMode,
            showCorrectAnswers = updatedExam.showCorrectAnswers,
            pendingReviewCount = pendingReviewCount,
            notifiedStudentsCount = notifiedStudentsCount
        )
    }

    @Transactional
    fun unpublishResults(
        callerId: UUID,
        examId: Long
    ): ExamResultReleaseStatusResponse {
        examAuthorizationService.requireExamAccess(callerId, examId)

        val exam = examRepository.findById(examId).orElseThrow { ExamNotFoundException() }
        val updatedExam = examRepository.save(
            exam.copy(
                resultsPublishedAt = null,
                resultsPublishedBy = null
            )
        )

        val pendingReviewCount = examAttemptRepository.countByExamIdAndAttemptStatusAndGradingStatusAndArchivedAtIsNull(
            examId = examId,
            attemptStatus = ExamAttemptStatus.SUBMITTED,
            gradingStatus = SubmissionGradingStatus.PENDING_MANUAL_REVIEW
        )

        return ExamResultReleaseStatusResponse(
            examId = updatedExam.id,
            resultsPublishedAt = updatedExam.resultsPublishedAt,
            resultVisibilityMode = updatedExam.resultVisibilityMode,
            showCorrectAnswers = updatedExam.showCorrectAnswers,
            pendingReviewCount = pendingReviewCount,
            notifiedStudentsCount = 0
        )
    }
}
