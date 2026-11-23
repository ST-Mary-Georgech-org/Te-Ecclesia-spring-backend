package org.teEcclesia.exams.service

import org.springframework.data.domain.Page
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.Pageable
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.teEcclesia.exams.api.dto.request.SubmitExamRequest
import org.teEcclesia.exams.api.dto.response.ExamSubmissionResponse
import org.teEcclesia.exams.api.dto.response.StudentExamSummaryResponse
import org.teEcclesia.exams.api.dto.response.TakeExamQuestionResponse
import org.teEcclesia.exams.api.dto.response.TakeExamResponse
import org.teEcclesia.exams.entity.Exam
import org.teEcclesia.exams.entity.ExamAnswer
import org.teEcclesia.exams.entity.ExamSubmission
import org.teEcclesia.exams.entity.enums.StudentExamStatus
import org.teEcclesia.exams.exception.ExamAlreadySubmittedException
import org.teEcclesia.exams.exception.ExamEndedException
import org.teEcclesia.exams.exception.ExamNotEligibleException
import org.teEcclesia.exams.exception.ExamNotFoundException
import org.teEcclesia.exams.exception.ExamNotStartedException
import org.teEcclesia.exams.exception.ExamValidationException
import org.teEcclesia.exams.repository.ExamAnswerRepository
import org.teEcclesia.exams.repository.ExamQuestionRepository
import org.teEcclesia.exams.repository.ExamRepository
import org.teEcclesia.exams.repository.ExamSubmissionRepository
import org.teEcclesia.identity.entity.User
import org.teEcclesia.identity.exception.ResourceNotFoundException
import org.teEcclesia.identity.repository.UserRepository
import java.time.Instant
import java.util.UUID

@Service
class StudentExamService(
    private val examRepository: ExamRepository,
    private val examQuestionRepository: ExamQuestionRepository,
    private val examSubmissionRepository: ExamSubmissionRepository,
    private val examAnswerRepository: ExamAnswerRepository,
    private val userRepository: UserRepository
) {

    @Transactional(readOnly = true)
    fun getMyExams(studentId: UUID, pageable: Pageable): Page<StudentExamSummaryResponse> {
        val user = userRepository.findById(studentId).orElseThrow {
            ResourceNotFoundException("error.user.not_found")
        }

        val levelId = user.deaconsSchoolLevel?.id
        val yearId = user.deaconsSchoolYear?.id
        val isEnrolled = user.deaconsSchoolRecords.any { it.enrolled }

        if (levelId == null || yearId == null || !isEnrolled) {
            return PageImpl(emptyList(), pageable, 0L)
        }

        val examsPage = examRepository.findExamsForStudent(levelId, yearId, pageable)
        val examIds = examsPage.content.map { it.id }

        val submittedExamIds = if (examIds.isEmpty()) {
            emptySet()
        } else {
            examSubmissionRepository.findSubmittedExamIdsByUser(studentId, examIds)
        }

        val questionCountMap = if (examIds.isEmpty()) {
            emptyMap()
        } else {
            examQuestionRepository.countQuestionsByExamIds(examIds)
                .associate { it.getExamId() to it.getQuestionCount().toInt() }
        }

        val now = Instant.now()
        return examsPage.map { exam ->
            val status = when {
                submittedExamIds.contains(exam.id) -> StudentExamStatus.SUBMITTED
                now.isBefore(exam.startAt) -> StudentExamStatus.UPCOMING
                now.isAfter(exam.endAt) -> StudentExamStatus.MISSED
                else -> StudentExamStatus.ACTIVE
            }

            StudentExamSummaryResponse(
                id = exam.id,
                title = exam.title,
                description = exam.description,
                startAt = exam.startAt,
                endAt = exam.endAt,
                status = status,
                questionCount = questionCountMap[exam.id] ?: 0
            )
        }
    }

    @Transactional(readOnly = true)
    fun getExamDetailsForSolving(studentId: UUID, examId: Long): TakeExamResponse {
        val (exam, _) = loadAndValidateActiveExamForStudent(studentId, examId, Instant.now())
        val questions = examQuestionRepository.findByExamIdOrderByQuestionOrderAsc(examId)

        return TakeExamResponse(
            id = exam.id,
            title = exam.title,
            description = exam.description,
            startAt = exam.startAt,
            endAt = exam.endAt,
            questions = questions.map {
                TakeExamQuestionResponse(
                    id = it.id,
                    questionText = it.questionText,
                    questionOrder = it.questionOrder
                )
            }
        )
    }

    @Transactional
    fun submitExam(studentId: UUID, examId: Long, request: SubmitExamRequest): ExamSubmissionResponse {
        val now = Instant.now()
        val (exam, _) = loadAndValidateActiveExamForStudent(studentId, examId, now)
        val questions = examQuestionRepository.findByExamIdOrderByQuestionOrderAsc(examId)

        val requiredQuestionIds = questions.map { it.id }.toSet()
        val answeredQuestionIds = request.answers.map { it.questionId }.toSet()

        if (request.answers.size != requiredQuestionIds.size || requiredQuestionIds != answeredQuestionIds) {
            throw ExamValidationException("error.exam.all_questions_required")
        }

        if (request.answers.any { it.answerText.isBlank() }) {
            throw ExamValidationException("error.exam.empty_answer_not_allowed")
        }

        val userRef = userRepository.getReferenceById(studentId)
        val examRef = examRepository.getReferenceById(examId)

        val submission = examSubmissionRepository.save(
            ExamSubmission(
                exam = examRef,
                user = userRef,
                submittedAt = now
            )
        )

        val answers = request.answers.map { ans ->
            ExamAnswer(
                submission = submission,
                question = examQuestionRepository.getReferenceById(ans.questionId),
                answerText = ans.answerText.trim()
            )
        }
        examAnswerRepository.saveAll(answers)

        return ExamSubmissionResponse(
            submissionId = submission.id,
            examId = exam.id,
            submittedAt = submission.submittedAt
        )
    }

    private fun loadAndValidateActiveExamForStudent(
        studentId: UUID,
        examId: Long,
        now: Instant
    ): Pair<Exam, User> {
        val exam = examRepository.findDetailedById(examId) ?: throw ExamNotFoundException()
        val user = userRepository.findById(studentId).orElseThrow {
            ResourceNotFoundException("error.user.not_found")
        }

        validateStudentEligibility(user, exam)

        if (now.isBefore(exam.startAt)) {
            throw ExamNotStartedException()
        }
        if (now.isAfter(exam.endAt)) {
            throw ExamEndedException()
        }
        if (examSubmissionRepository.existsByExamIdAndUserId(examId, studentId)) {
            throw ExamAlreadySubmittedException()
        }

        return exam to user
    }

    private fun validateStudentEligibility(user: User, exam: Exam) {
        val isEnrolled = user.deaconsSchoolRecords.any { it.enrolled }
        val matchesLevel = user.deaconsSchoolLevel?.id == exam.level.id
        val matchesYear = exam.targetYears.any { it.id == user.deaconsSchoolYear?.id }

        if (!isEnrolled || !matchesLevel || !matchesYear) {
            throw ExamNotEligibleException()
        }
    }
}
