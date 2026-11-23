package org.teEcclesia.exams.service

import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.teEcclesia.exams.api.dto.request.CreateExamRequest
import org.teEcclesia.exams.api.dto.response.AdminExamDetailResponse
import org.teEcclesia.exams.api.dto.response.AdminExamSummaryResponse
import org.teEcclesia.exams.api.dto.response.DeaconsSchoolLevelExamCountResponse
import org.teEcclesia.exams.api.dto.response.ExamQuestionResponse
import org.teEcclesia.exams.entity.Exam
import org.teEcclesia.exams.entity.ExamQuestion
import org.teEcclesia.exams.entity.enums.AdminExamStatus
import org.teEcclesia.exams.exception.ExamValidationException
import org.teEcclesia.exams.repository.ExamQuestionRepository
import org.teEcclesia.exams.repository.ExamRepository
import org.teEcclesia.identity.exception.ResourceNotFoundException
import org.teEcclesia.identity.repository.DeaconsSchoolLevelRepository
import org.teEcclesia.identity.repository.DeaconsSchoolYearRepository
import org.teEcclesia.identity.repository.UserRepository
import java.time.Instant
import java.util.UUID

@Service
class AdminExamService(
    private val examRepository: ExamRepository,
    private val examQuestionRepository: ExamQuestionRepository,
    private val levelRepository: DeaconsSchoolLevelRepository,
    private val yearRepository: DeaconsSchoolYearRepository,
    private val userRepository: UserRepository
) {

    @Transactional(readOnly = true)
    fun getLevelsWithExamCount(pageable: Pageable): Page<DeaconsSchoolLevelExamCountResponse> {
        return examRepository.findLevelsWithExamCount(pageable).map { projection ->
            DeaconsSchoolLevelExamCountResponse(
                id = projection.getId(),
                name = projection.getName(),
                examCount = projection.getExamCount()
            )
        }
    }

    @Transactional(readOnly = true)
    fun getExamsByLevel(levelId: Long, pageable: Pageable): Page<AdminExamSummaryResponse> {
        val examsPage = examRepository.findSummariesByLevelId(levelId, pageable)
        val examIds = examsPage.content.map { it.getId() }

        val questionCountMap = if (examIds.isEmpty()) {
            emptyMap()
        } else {
            examQuestionRepository.countQuestionsByExamIds(examIds)
                .associate { it.getExamId() to it.getQuestionCount().toInt() }
        }

        val targetYearsMap = if (examIds.isEmpty()) {
            emptyMap()
        } else {
            examRepository.findTargetYearIdsByExamIds(examIds)
                .groupBy({ it.getExamId() }, { it.getYearId() })
        }

        val now = Instant.now()
        return examsPage.map { exam ->
            AdminExamSummaryResponse(
                id = exam.getId(),
                title = exam.getTitle(),
                description = exam.getDescription(),
                levelId = levelId,
                targetYearIds = targetYearsMap[exam.getId()].orEmpty(),
                startAt = exam.getStartAt(),
                endAt = exam.getEndAt(),
                status = resolveAdminExamStatus(exam.getStartAt(), exam.getEndAt(), now),
                questionCount = questionCountMap[exam.getId()] ?: 0
            )
        }
    }

    @Transactional
    fun createExam(creatorId: UUID, request: CreateExamRequest): AdminExamDetailResponse {
        if (!request.endAt.isAfter(request.startAt)) {
            throw ExamValidationException("error.exam.invalid_time_range")
        }
        val distinctYearIds = request.targetYearIds.distinct()
        if (distinctYearIds.isEmpty()) {
            throw ExamValidationException("error.exam.empty_target_years")
        }
        if (request.questions.isEmpty()) {
            throw ExamValidationException("error.exam.empty_questions")
        }
        if (!levelRepository.existsById(request.levelId)) {
            throw ResourceNotFoundException("error.deacons_level_not_found")
        }

        val targetYears = yearRepository.findAllById(distinctYearIds).toSet()
        if (targetYears.size != distinctYearIds.size) {
            throw ResourceNotFoundException("error.deacons_year_not_found")
        }

        val levelRef = levelRepository.getReferenceById(request.levelId)
        val userRef = userRepository.getReferenceById(creatorId)

        val exam = examRepository.save(
            Exam(
                title = request.title.trim(),
                description = request.description?.trim()?.ifEmpty { null },
                level = levelRef,
                targetYears = targetYears,
                startAt = request.startAt,
                endAt = request.endAt,
                createdBy = userRef
            )
        )

        val questions = request.questions.map { q ->
            ExamQuestion(
                exam = exam,
                questionText = q.questionText.trim(),
                questionOrder = q.questionOrder
            )
        }
        val savedQuestions = examQuestionRepository.saveAll(questions)

        val now = Instant.now()
        return AdminExamDetailResponse(
            id = exam.id,
            title = exam.title,
            description = exam.description,
            levelId = exam.level.id,
            targetYearIds = targetYears.map { it.id },
            startAt = exam.startAt,
            endAt = exam.endAt,
            status = resolveAdminExamStatus(exam.startAt, exam.endAt, now),
            questions = savedQuestions.map {
                ExamQuestionResponse(
                    id = it.id,
                    questionText = it.questionText,
                    questionOrder = it.questionOrder
                )
            }
        )
    }

    private fun resolveAdminExamStatus(startAt: Instant, endAt: Instant, now: Instant): AdminExamStatus {
        return when {
            now.isBefore(startAt) -> AdminExamStatus.UPCOMING
            now.isAfter(endAt) -> AdminExamStatus.ENDED
            else -> AdminExamStatus.ACTIVE
        }
    }
}
