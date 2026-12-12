package org.teEcclesia.exams.service

import org.springframework.beans.factory.annotation.Value
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.teEcclesia.exams.api.dto.request.CreateExamRequest
import org.teEcclesia.exams.api.dto.request.GradeSubmissionRequest
import org.teEcclesia.exams.api.dto.request.UpdateAttemptMaxScoreRequest
import org.teEcclesia.exams.api.dto.response.AdminAnswerOptionReviewResponse
import org.teEcclesia.exams.api.dto.response.AdminBlankAnswerReviewResponse
import org.teEcclesia.exams.api.dto.response.AdminBlockedUserResponse
import org.teEcclesia.exams.api.dto.response.AdminBlueprintRuleResponse
import org.teEcclesia.exams.api.dto.response.AdminExamAttendanceEventResponse
import org.teEcclesia.exams.api.dto.response.AdminExamDetailResponse
import org.teEcclesia.exams.api.dto.response.AdminExamSubmissionsResponse
import org.teEcclesia.exams.api.dto.response.AdminExamSummaryResponse
import org.teEcclesia.exams.api.dto.response.AdminGradingLogItemResponse
import org.teEcclesia.exams.api.dto.response.AdminGradingLogResponse
import org.teEcclesia.exams.api.dto.response.AdminPinnedQuestionResponse
import org.teEcclesia.exams.api.dto.response.AdminSubmissionAnswerDetailResponse
import org.teEcclesia.exams.api.dto.response.AdminSubmissionDetailResponse
import org.teEcclesia.exams.api.dto.response.AdminSubmissionSummaryResponse
import org.teEcclesia.exams.api.dto.response.DeaconsSchoolLevelExamCountResponse
import org.teEcclesia.exams.api.dto.response.QuestionTopicLessonResponse
import org.teEcclesia.exams.api.dto.response.TakeExamResponse
import org.teEcclesia.exams.engine.AppFlavorParser
import org.teEcclesia.exams.engine.BlueprintRuleInput
import org.teEcclesia.exams.engine.ExamAttemptSampler
import org.teEcclesia.exams.engine.ExamBlueprintValidator
import org.teEcclesia.exams.engine.ExamQuestionResponseMapper
import org.teEcclesia.exams.engine.PinnedQuestionInput
import org.teEcclesia.exams.engine.QuestionPoolCandidate
import org.teEcclesia.exams.engine.ScoreDistributor
import org.teEcclesia.exams.engine.TextNormalizer
import org.teEcclesia.exams.entity.Exam
import org.teEcclesia.exams.entity.ExamAnswer
import org.teEcclesia.exams.entity.ExamAnswerSelection
import org.teEcclesia.exams.entity.ExamAttempt
import org.teEcclesia.exams.entity.ExamAttendanceEvent
import org.teEcclesia.exams.entity.ExamBlockedUser
import org.teEcclesia.exams.entity.ExamBlueprintRule
import org.teEcclesia.exams.entity.ExamGradingLog
import org.teEcclesia.exams.entity.ExamGradingLogItem
import org.teEcclesia.exams.entity.ExamPinnedQuestion
import org.teEcclesia.exams.entity.QuestionBank
import org.teEcclesia.exams.entity.QuestionBankAcceptedAnswer
import org.teEcclesia.exams.entity.QuestionBankOption
import org.teEcclesia.exams.entity.QuestionTopic
import org.teEcclesia.exams.entity.QuestionTopicLesson
import org.teEcclesia.exams.entity.enums.AdminExamStatus
import org.teEcclesia.exams.entity.enums.AdminSubmissionFilterStatus
import org.teEcclesia.exams.entity.enums.AnswerGradingStatus
import org.teEcclesia.exams.entity.enums.ExamAttemptStatus
import org.teEcclesia.exams.entity.enums.ExamType
import org.teEcclesia.exams.entity.enums.GradingActionType
import org.teEcclesia.exams.entity.enums.QuestionType
import org.teEcclesia.exams.entity.enums.SubmissionGradingStatus
import org.teEcclesia.exams.exception.BankQuestionNotFoundException
import org.teEcclesia.exams.exception.ExamAnswerNotFoundException
import org.teEcclesia.exams.exception.ExamAttemptNotFoundException
import org.teEcclesia.exams.exception.ExamNotFoundException
import org.teEcclesia.exams.exception.ExamValidationException
import org.teEcclesia.exams.exception.QuestionTopicLessonNotFoundException
import org.teEcclesia.exams.exception.QuestionTopicNotFoundException
import org.teEcclesia.exams.repository.ExamAnswerRepository
import org.teEcclesia.exams.repository.ExamAnswerSelectionRepository
import org.teEcclesia.exams.repository.ExamAttemptQuestionRepository
import org.teEcclesia.exams.repository.ExamAttemptRepository
import org.teEcclesia.exams.repository.ExamAttendanceEventRepository
import org.teEcclesia.exams.repository.ExamBlockedUserRepository
import org.teEcclesia.exams.repository.ExamBlueprintRuleRepository
import org.teEcclesia.exams.repository.ExamGradingLogItemRepository
import org.teEcclesia.exams.repository.ExamGradingLogRepository
import org.teEcclesia.exams.repository.ExamPinnedQuestionRepository
import org.teEcclesia.exams.repository.ExamRepository
import org.teEcclesia.exams.repository.QuestionBankAcceptedAnswerRepository
import org.teEcclesia.exams.repository.QuestionBankOptionRepository
import org.teEcclesia.exams.repository.QuestionBankRepository
import org.teEcclesia.exams.repository.QuestionTopicLessonRepository
import org.teEcclesia.exams.repository.QuestionTopicRepository
import org.teEcclesia.exams.repository.projection.BlockedUserSummaryProjection
import org.teEcclesia.identity.attendance.repository.ServiceEventRepository
import org.teEcclesia.identity.attendance.repository.projection.ServiceEventSearchProjection
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolYear
import org.teEcclesia.identity.exception.ResourceNotFoundException
import org.teEcclesia.identity.repository.DeaconsSchoolLevelRepository
import org.teEcclesia.identity.repository.DeaconsSchoolYearRepository
import org.teEcclesia.identity.repository.UserRepository
import org.teEcclesia.storage.service.ExamMediaStorageService
import java.math.BigDecimal
import java.math.RoundingMode
import java.net.URI
import java.time.Instant
import java.util.UUID

@Service
class AdminExamService(
    private val examRepository: ExamRepository,
    private val examBlueprintRuleRepository: ExamBlueprintRuleRepository,
    private val examPinnedQuestionRepository: ExamPinnedQuestionRepository,
    private val examBlockedUserRepository: ExamBlockedUserRepository,
    private val examAttendanceEventRepository: ExamAttendanceEventRepository,
    private val examAttemptRepository: ExamAttemptRepository,
    private val examAttemptQuestionRepository: ExamAttemptQuestionRepository,
    private val examAnswerRepository: ExamAnswerRepository,
    private val examAnswerSelectionRepository: ExamAnswerSelectionRepository,
    private val examGradingLogRepository: ExamGradingLogRepository,
    private val examGradingLogItemRepository: ExamGradingLogItemRepository,
    private val questionTopicRepository: QuestionTopicRepository,
    private val questionTopicLessonRepository: QuestionTopicLessonRepository,
    private val questionBankRepository: QuestionBankRepository,
    private val questionBankOptionRepository: QuestionBankOptionRepository,
    private val questionBankAcceptedAnswerRepository: QuestionBankAcceptedAnswerRepository,
    private val levelRepository: DeaconsSchoolLevelRepository,
    private val yearRepository: DeaconsSchoolYearRepository,
    private val userRepository: UserRepository,
    private val serviceEventRepository: ServiceEventRepository,
    private val examBlueprintValidator: ExamBlueprintValidator,
    private val examAttemptSampler: ExamAttemptSampler,
    private val examQuestionResponseMapper: ExamQuestionResponseMapper,
    private val examMediaStorageService: ExamMediaStorageService,
    private val textNormalizer: TextNormalizer,
    @param:Value("\${identity.resources.profile-image-directory:profile}") private val profileImageDirectory: String
) {

    @Transactional(readOnly = true)
    fun getLevelsWithExamCount(
        pageable: Pageable,
        scope: ExamAccessScope
    ): Page<DeaconsSchoolLevelExamCountResponse> {
        val page = if (scope.isFullAccess) {
            examRepository.findLevelsWithExamCount(pageable)
        } else {
            examRepository.findLevelsWithExamCountByLevelIds(scope.allowedLevelIds, pageable)
        }
        return page.map { projection ->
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

        val targetYearsMap = if (examIds.isEmpty()) {
            emptyMap()
        } else {
            examRepository.findTargetYearIdsByExamIds(examIds)
                .groupBy({ it.getExamId() }, { it.getYearId() })
        }

        val ruleCountMap = if (examIds.isEmpty()) {
            emptyMap()
        } else {
            examBlueprintRuleRepository.sumRuleQuestionCountsByExamIds(examIds)
                .associate { it.getExamId() to it.getCountValue().toInt() }
        }

        val pinnedCountMap = if (examIds.isEmpty()) {
            emptyMap()
        } else {
            examPinnedQuestionRepository.countPinnedByExamIds(examIds)
                .associate { it.getExamId() to it.getCountValue().toInt() }
        }

        val statsMap = if (examIds.isEmpty()) {
            emptyMap()
        } else {
            examAttemptRepository.findSubmissionStatsByExamIds(
                examIds = examIds,
                submittedStatus = ExamAttemptStatus.SUBMITTED,
                pendingStatus = SubmissionGradingStatus.PENDING_MANUAL_REVIEW
            ).associateBy { it.getExamId() }
        }

        val now = Instant.now()
        return examsPage.map { exam ->
            val stats = statsMap[exam.getId()]
            val totalQuestions = (ruleCountMap[exam.getId()] ?: 0) + (pinnedCountMap[exam.getId()] ?: 0)
            AdminExamSummaryResponse(
                id = exam.getId(),
                title = exam.getTitle(),
                description = exam.getDescription(),
                levelId = levelId,
                defaultTopicId = exam.getDefaultTopicId(),
                defaultTopicName = exam.getDefaultTopicName(),
                totalScore = exam.getTotalScore(),
                passingScore = exam.getPassingScore(),
                examType = exam.getExamType(),
                shuffleQuestions = exam.getShuffleQuestions(),
                showQuestionPoints = exam.getShowQuestionPoints(),
                targetYearIds = targetYearsMap[exam.getId()].orEmpty(),
                startAt = exam.getStartAt(),
                endAt = exam.getEndAt(),
                durationMinutes = exam.getDurationMinutes(),
                resourceUrl = exam.getResourceUrl(),
                resourceLabel = exam.getResourceLabel(),
                status = resolveAdminExamStatus(exam.getStartAt(), exam.getEndAt(), now),
                resultsPublished = exam.getResultsPublishedAt() != null,
                resultsPublishedAt = exam.getResultsPublishedAt(),
                questionCount = totalQuestions,
                submissionCount = stats?.getSubmissionCount()?.toInt() ?: 0,
                pendingReviewCount = stats?.getPendingReviewCount()?.toInt() ?: 0
            )
        }
    }

    @Transactional(readOnly = true)
    fun getExamDetail(examId: Long): AdminExamDetailResponse {
        val exam = examRepository.findDetailedById(examId) ?: throw ExamNotFoundException()
        val rules = examBlueprintRuleRepository.findByExamIdOrderByDisplayOrderAsc(examId)
        val pinned = examPinnedQuestionRepository.findByExamIdOrderByDisplayOrderAsc(examId)
        val blockedUsers = examBlockedUserRepository.findBlockedUserSummariesByExamId(examId)
        val attendanceEventIds = examAttendanceEventRepository.findEventIdsByExamId(examId)
        val attendanceEvents = if (attendanceEventIds.isEmpty()) {
            emptyList()
        } else {
            serviceEventRepository.findSearchDetailsByIdIn(attendanceEventIds)
        }
        return buildAdminExamDetailResponse(
            exam = exam,
            defaultTopic = exam.defaultTopic,
            targetYears = exam.targetYears,
            rules = rules,
            pinnedQuestions = pinned,
            blockedUsers = blockedUsers,
            attendanceEvents = attendanceEvents
        )
    }

    @Transactional
    fun createExam(creatorId: UUID, request: CreateExamRequest): AdminExamDetailResponse {
        val examType = request.examType ?: ExamType.ONLINE
        val targetYears = validateExamRequestAndLoadYears(request, examType)
        val (blockedUsers, attendanceEvents) = validateAndLoadBlockingTargets(request)
        val topicsById = loadTopicsById(request)
        val lessonsById = loadLessonsById(request)
        if (examType == ExamType.DIRECT_GRADE) {
            if (request.blueprintRules.isNotEmpty() || request.pinnedQuestions.isNotEmpty()) {
                throw ExamValidationException("error.exam.direct_grade_no_questions")
            }
        } else {
            validateBlueprint(request)
        }

        val levelRef = levelRepository.getReferenceById(request.levelId)
        val userRef = userRepository.getReferenceById(creatorId)
        val defaultTopic = request.defaultTopicId?.let { topicsById[it] }
        val normalizedResourceUrl = normalizeAndValidateResourceUrl(request.resourceUrl)
        val normalizedResourceLabel = if (normalizedResourceUrl == null) {
            null
        } else {
            request.resourceLabel?.trim()?.ifEmpty { null }?.take(255)
        }

        val exam = examRepository.save(
            Exam(
                title = request.title.trim(),
                description = request.description?.trim()?.ifEmpty { null },
                level = levelRef,
                defaultTopic = defaultTopic,
                targetYears = targetYears,
                totalScore = request.totalScore,
                passingScore = request.passingScore,
                examType = examType,
                shuffleQuestions = if (examType == ExamType.DIRECT_GRADE) false else request.shuffleQuestions,
                showQuestionPoints = if (examType == ExamType.DIRECT_GRADE) false else request.showQuestionPoints,
                minAttendancePercentage = request.minAttendancePercentage,
                startAt = request.startAt,
                endAt = request.endAt,
                durationMinutes = request.durationMinutes,
                resourceUrl = normalizedResourceUrl,
                resourceLabel = normalizedResourceLabel,
                createdBy = userRef
            )
        )

        val (savedRules, savedPinned) = saveRulesAndPinned(exam, request, topicsById, lessonsById)
        saveBlockingTargets(exam, blockedUsers.map { it.getId() }, attendanceEvents.map { it.getId() })
        return buildAdminExamDetailResponse(
            exam = exam,
            defaultTopic = defaultTopic,
            targetYears = targetYears,
            rules = savedRules,
            pinnedQuestions = savedPinned,
            blockedUsers = blockedUsers,
            attendanceEvents = attendanceEvents
        )
    }

    @Transactional
    fun updateExam(examId: Long, request: CreateExamRequest): AdminExamDetailResponse {
        val managedExam = examRepository.findDetailedById(examId) ?: throw ExamNotFoundException()
        if (request.examType != null && request.examType != managedExam.examType) {
            throw ExamValidationException("error.exam.cannot_change_exam_type")
        }
        val targetYears = validateExamRequestAndLoadYears(request, managedExam.examType)
        val (blockedUsers, attendanceEvents) = validateAndLoadBlockingTargets(request)
        val topicsById = loadTopicsById(request)
        val lessonsById = loadLessonsById(request)
        if (managedExam.examType == ExamType.DIRECT_GRADE) {
            if (request.blueprintRules.isNotEmpty() || request.pinnedQuestions.isNotEmpty()) {
                throw ExamValidationException("error.exam.direct_grade_no_questions")
            }
        } else {
            validateBlueprint(request)
        }

        examBlueprintRuleRepository.deleteLessonLinksByExamId(examId)
        examBlueprintRuleRepository.deleteByExamId(examId)
        examPinnedQuestionRepository.deleteByExamId(examId)
        examBlockedUserRepository.deleteByExamId(examId)
        examAttendanceEventRepository.deleteByExamId(examId)

        val levelRef = if (request.levelId == managedExam.level.id) {
            managedExam.level
        } else {
            levelRepository.getReferenceById(request.levelId)
        }
        val defaultTopic = request.defaultTopicId?.let { topicsById[it] }
        val defaultTopicRef = request.defaultTopicId?.let { questionTopicRepository.getReferenceById(it) }
        val managedTargetYears = targetYears.map { yearRepository.getReferenceById(it.id) }.toSet()
        val normalizedResourceUrl = normalizeAndValidateResourceUrl(request.resourceUrl)
        val normalizedResourceLabel = if (normalizedResourceUrl == null) {
            null
        } else {
            request.resourceLabel?.trim()?.ifEmpty { null }?.take(255)
        }

        val savedExam = examRepository.save(
            managedExam.copy(
                title = request.title.trim(),
                description = request.description?.trim()?.ifEmpty { null },
                level = levelRef,
                defaultTopic = defaultTopicRef,
                targetYears = managedTargetYears,
                totalScore = request.totalScore,
                passingScore = request.passingScore,
                shuffleQuestions = if (managedExam.examType == ExamType.DIRECT_GRADE) false else request.shuffleQuestions,
                showQuestionPoints = if (managedExam.examType == ExamType.DIRECT_GRADE) false else request.showQuestionPoints,
                minAttendancePercentage = request.minAttendancePercentage,
                startAt = request.startAt,
                endAt = request.endAt,
                durationMinutes = request.durationMinutes,
                resourceUrl = normalizedResourceUrl,
                resourceLabel = normalizedResourceLabel
            )
        )

        val (savedRules, savedPinned) = saveRulesAndPinned(
            exam = savedExam,
            request = request,
            topicsById = topicsById.keys.associateWith { questionTopicRepository.getReferenceById(it) },
            lessonsById = lessonsById.keys.associateWith { questionTopicLessonRepository.getReferenceById(it) }
        )
        saveBlockingTargets(savedExam, blockedUsers.map { it.getId() }, attendanceEvents.map { it.getId() })
        val responseRules = savedRules.map { rule ->
            rule.copy(
                topic = rule.topic?.id?.let { topicsById[it] },
                lessons = rule.lessons.mapNotNull { lessonsById[it.id] }.toSet()
            )
        }
        return buildAdminExamDetailResponse(
            exam = savedExam,
            defaultTopic = defaultTopic,
            targetYears = targetYears,
            rules = responseRules,
            pinnedQuestions = savedPinned,
            blockedUsers = blockedUsers,
            attendanceEvents = attendanceEvents
        )
    }

    @Transactional(readOnly = true)
    fun previewExamAsStudent(examId: Long, appFlavorHeader: String?): TakeExamResponse {
        val exam = examRepository.findDetailedById(examId) ?: throw ExamNotFoundException()
        if (exam.examType == ExamType.DIRECT_GRADE) {
            throw ExamValidationException("error.exam.direct_grade_no_preview")
        }
        val appFlavor = AppFlavorParser.parse(appFlavorHeader)
        val rules = examBlueprintRuleRepository.findByExamIdOrderByDisplayOrderAsc(examId)
        val pinned = examPinnedQuestionRepository.findByExamIdOrderByDisplayOrderAsc(examId)
        val activePool = loadActivePoolCandidates(exam.level.id)

        val sampled = examAttemptSampler.sampleQuestions(
            exam = exam,
            rules = rules,
            pinnedQuestions = pinned,
            activePool = activePool,
            seenRootIds = emptySet(),
            appFlavor = appFlavor
        )

        val chosenIds = sampled.map { it.questionId }.distinct()
        val questionsById = if (chosenIds.isEmpty()) {
            emptyMap()
        } else {
            questionBankRepository.findWithTopicByIdIn(chosenIds).associateBy { it.id }
        }
        val questionDtos = examQuestionResponseMapper.mapFromSampled(
            sampledQuestions = sampled,
            questionsById = questionsById,
            showQuestionPoints = exam.showQuestionPoints
        )
        val now = Instant.now()
        val effectiveEndAt = exam.durationMinutes?.let { now.plusSeconds(it.toLong() * 60L) } ?: exam.endAt
        return TakeExamResponse(
            id = exam.id,
            attemptId = UUID.randomUUID(),
            title = exam.title,
            description = exam.description,
            totalScore = exam.totalScore,
            showQuestionPoints = exam.showQuestionPoints,
            startAt = exam.startAt,
            endAt = exam.endAt,
            durationMinutes = exam.durationMinutes,
            startedAt = now,
            effectiveEndAt = effectiveEndAt,
            resourceUrl = exam.resourceUrl,
            resourceLabel = exam.resourceLabel,
            questions = questionDtos
        )
    }

    private fun validateExamRequestAndLoadYears(
        request: CreateExamRequest,
        examType: ExamType
    ): Set<DeaconsSchoolYear> {
        if (request.passingScore != null) {
            if (request.passingScore < BigDecimal.ZERO || request.passingScore > request.totalScore) {
                throw ExamValidationException("error.exam.invalid_passing_score")
            }
        }
        if (request.durationMinutes != null) {
            if (examType != ExamType.ONLINE || request.durationMinutes !in 1..1440) {
                throw ExamValidationException("error.exam.invalid_duration_minutes")
            }
        }
        normalizeAndValidateResourceUrl(request.resourceUrl)
        val validTimeRange = if (examType == ExamType.DIRECT_GRADE) {
            !request.endAt.isBefore(request.startAt)
        } else {
            request.endAt.isAfter(request.startAt)
        }
        if (!validTimeRange) {
            throw ExamValidationException("error.exam.invalid_time_range")
        }
        val distinctYearIds = request.targetYearIds.distinct()
        if (distinctYearIds.isEmpty()) {
            throw ExamValidationException("error.exam.empty_target_years")
        }
        if (!levelRepository.existsById(request.levelId)) {
            throw ResourceNotFoundException("error.deacons_level_not_found")
        }

        val targetYears = yearRepository.findAllById(distinctYearIds).toSet()
        if (targetYears.size != distinctYearIds.size) {
            throw ResourceNotFoundException("error.deacons_year_not_found")
        }
        return targetYears
    }

    private fun loadTopicsById(request: CreateExamRequest): Map<Long, QuestionTopic> {
        val topicIdsNeeded = (listOfNotNull(request.defaultTopicId) + request.blueprintRules.mapNotNull { it.topicId }).distinct()
        if (topicIdsNeeded.isEmpty()) {
            return emptyMap()
        }
        val found = questionTopicRepository.findByIdInAndLevelId(topicIdsNeeded, request.levelId)
            .associateBy { it.id }
        if (found.size != topicIdsNeeded.size) {
            throw QuestionTopicNotFoundException()
        }
        return found
    }

    private fun loadLessonsById(request: CreateExamRequest): Map<Long, QuestionTopicLesson> {
        request.blueprintRules.forEach { rule ->
            if (rule.lessonIds.isNotEmpty() && rule.topicId == null) {
                throw ExamValidationException("error.exam.lesson_requires_topic")
            }
        }
        val allLessonIds = request.blueprintRules.flatMap { it.lessonIds }.distinct()
        val lessonsById = if (allLessonIds.isEmpty()) {
            emptyMap()
        } else {
            questionTopicLessonRepository.findAllById(allLessonIds).associateBy { it.id }
        }
        request.blueprintRules.forEach { rule ->
            rule.lessonIds.forEach { lessonId ->
                val lesson = lessonsById[lessonId] ?: throw QuestionTopicLessonNotFoundException()
                if (lesson.topic.id != rule.topicId) {
                    throw QuestionTopicLessonNotFoundException()
                }
            }
        }
        return lessonsById
    }

    private fun loadActivePoolCandidates(levelId: Long): List<QuestionPoolCandidate> {
        return questionBankRepository.findActivePoolCandidatesByLevelId(levelId).map {
            QuestionPoolCandidate(
                id = it.getId(),
                levelId = it.getLevelId(),
                topicId = it.getTopicId(),
                lessonId = it.getLessonId(),
                questionType = it.getQuestionType(),
                difficulty = it.getDifficulty(),
                basePoints = it.getBasePoints(),
                rootQuestionId = it.getRootQuestionId(),
                isActive = it.getIsActive()
            )
        }
    }

    private fun validateBlueprint(request: CreateExamRequest) {
        val activePool = loadActivePoolCandidates(request.levelId)
        val ruleInputs = request.blueprintRules.map {
            BlueprintRuleInput(
                topicId = it.topicId,
                lessonIds = it.lessonIds.toSet(),
                questionType = it.questionType,
                difficulty = it.difficulty,
                questionCount = it.questionCount,
                displayOrder = it.displayOrder
            )
        }
        val pinnedInputs = request.pinnedQuestions.map {
            PinnedQuestionInput(
                questionId = it.questionId,
                displayOrder = it.displayOrder
            )
        }

        examBlueprintValidator.validate(
            levelId = request.levelId,
            totalScore = request.totalScore,
            rules = ruleInputs,
            pinnedQuestions = pinnedInputs,
            activeLevelQuestions = activePool
        )
    }

    private fun saveRulesAndPinned(
        exam: Exam,
        request: CreateExamRequest,
        topicsById: Map<Long, QuestionTopic>,
        lessonsById: Map<Long, QuestionTopicLesson>
    ): Pair<List<ExamBlueprintRule>, List<ExamPinnedQuestion>> {
        val ruleEntities = request.blueprintRules.map { rule ->
            ExamBlueprintRule(
                exam = exam,
                topic = rule.topicId?.let { topicsById[it] },
                lessons = rule.lessonIds.distinct().mapNotNull { lessonsById[it] }.toSet(),
                questionType = rule.questionType,
                difficulty = rule.difficulty,
                questionCount = rule.questionCount,
                displayOrder = rule.displayOrder
            )
        }
        val savedRules = if (ruleEntities.isEmpty()) {
            emptyList()
        } else {
            examBlueprintRuleRepository.saveAll(ruleEntities)
        }

        val pinnedIds = request.pinnedQuestions.map { it.questionId }.distinct()
        val pinnedQuestionsById = if (pinnedIds.isEmpty()) {
            emptyMap()
        } else {
            questionBankRepository.findWithTopicByIdIn(pinnedIds).associateBy { it.id }
        }
        val pinnedEntities = request.pinnedQuestions.map { pinned ->
            val bankQuestion = pinnedQuestionsById[pinned.questionId] ?: throw BankQuestionNotFoundException()
            ExamPinnedQuestion(
                exam = exam,
                question = bankQuestion,
                displayOrder = pinned.displayOrder
            )
        }
        val savedPinned = if (pinnedEntities.isEmpty()) {
            emptyList()
        } else {
            examPinnedQuestionRepository.saveAll(pinnedEntities)
        }
        return savedRules to savedPinned
    }

    private fun validateAndLoadBlockingTargets(
        request: CreateExamRequest
    ): Pair<List<BlockedUserSummaryProjection>, List<ServiceEventSearchProjection>> {
        val minPercentage = request.minAttendancePercentage
        val distinctEventIds = request.attendanceEventIds.distinct()

        if (minPercentage != null) {
            if (minPercentage !in 1..100) {
                throw ExamValidationException("error.exam.invalid_attendance_percentage")
            }
            if (distinctEventIds.isEmpty()) {
                throw ExamValidationException("error.exam.attendance_events_required")
            }
        } else if (distinctEventIds.isNotEmpty()) {
            throw ExamValidationException("error.exam.attendance_percentage_required")
        }

        val distinctBlockedUserIds = request.blockedUserIds.distinct()
        val blockedUsers = if (distinctBlockedUserIds.isEmpty()) {
            emptyList()
        } else {
            val found = examBlockedUserRepository.findUserSummariesByIds(distinctBlockedUserIds)
            if (found.size != distinctBlockedUserIds.size) {
                throw ResourceNotFoundException("error.exam.blocked_users_not_found")
            }
            found
        }

        val attendanceEvents = if (distinctEventIds.isEmpty()) {
            emptyList()
        } else {
            val found = serviceEventRepository.findSearchDetailsByIdIn(distinctEventIds)
            if (found.size != distinctEventIds.size) {
                throw ResourceNotFoundException("error.exam.attendance_events_not_found")
            }
            found
        }

        return blockedUsers to attendanceEvents
    }

    private fun saveBlockingTargets(
        exam: Exam,
        blockedUserIds: List<UUID>,
        attendanceEventIds: List<Long>
    ) {
        if (blockedUserIds.isNotEmpty()) {
            val blockedEntities = blockedUserIds.map { userId ->
                ExamBlockedUser(
                    exam = exam,
                    user = userRepository.getReferenceById(userId)
                )
            }
            examBlockedUserRepository.saveAll(blockedEntities)
        }
        if (attendanceEventIds.isNotEmpty()) {
            val attendanceEntities = attendanceEventIds.map { eventId ->
                ExamAttendanceEvent(
                    exam = exam,
                    eventId = eventId
                )
            }
            examAttendanceEventRepository.saveAll(attendanceEntities)
        }
    }

    private fun buildAdminExamDetailResponse(
        exam: Exam,
        defaultTopic: QuestionTopic?,
        targetYears: Set<DeaconsSchoolYear>,
        rules: List<ExamBlueprintRule>,
        pinnedQuestions: List<ExamPinnedQuestion>,
        blockedUsers: List<BlockedUserSummaryProjection>,
        attendanceEvents: List<ServiceEventSearchProjection>
    ): AdminExamDetailResponse {
        val now = Instant.now()
        return AdminExamDetailResponse(
            id = exam.id,
            title = exam.title,
            description = exam.description,
            levelId = exam.level.id,
            defaultTopicId = defaultTopic?.id,
            defaultTopicName = defaultTopic?.name,
            totalScore = exam.totalScore,
            passingScore = exam.passingScore,
            examType = exam.examType,
            shuffleQuestions = exam.shuffleQuestions,
            showQuestionPoints = exam.showQuestionPoints,
            targetYearIds = targetYears.map { it.id },
            startAt = exam.startAt,
            endAt = exam.endAt,
            durationMinutes = exam.durationMinutes,
            resourceUrl = exam.resourceUrl,
            resourceLabel = exam.resourceLabel,
            status = resolveAdminExamStatus(exam.startAt, exam.endAt, now),
            resultsPublished = exam.resultsPublishedAt != null,
            resultsPublishedAt = exam.resultsPublishedAt,
            resultVisibilityMode = exam.resultVisibilityMode,
            showCorrectAnswers = exam.showCorrectAnswers,
            blueprintRules = rules.sortedBy { it.displayOrder }.map { rule ->
                AdminBlueprintRuleResponse(
                    id = rule.id,
                    topicId = rule.topic?.id,
                    topicName = rule.topic?.name,
                    lessons = rule.lessons.sortedBy { it.lessonNumber }.map { lesson ->
                        QuestionTopicLessonResponse(
                            id = lesson.id,
                            topicId = lesson.topic.id,
                            lessonNumber = lesson.lessonNumber,
                            title = lesson.title
                        )
                    },
                    questionType = rule.questionType,
                    difficulty = rule.difficulty,
                    questionCount = rule.questionCount,
                    displayOrder = rule.displayOrder
                )
            },
            pinnedQuestions = pinnedQuestions.sortedBy { it.displayOrder }.map { pinned ->
                AdminPinnedQuestionResponse(
                    id = pinned.id,
                    questionId = pinned.question.id,
                    questionText = pinned.question.questionText,
                    questionType = pinned.question.questionType,
                    difficulty = pinned.question.difficulty,
                    basePoints = pinned.question.basePoints,
                    displayOrder = pinned.displayOrder
                )
            },
            blockedUsers = blockedUsers.map { user ->
                AdminBlockedUserResponse(
                    id = user.getId(),
                    name = listOf(user.getFirstName(), user.getSecondName(), user.getThirdName(), user.getLastName())
                        .filter { it.isNotBlank() }
                        .joinToString(" "),
                    code = user.getCode(),
                    imageUrl = resolveProfileImageUrl(user.getImageUrl()),
                    deaconsSchoolLevelName = user.getDeaconsSchoolLevelName(),
                    deaconsSchoolYearName = user.getDeaconsSchoolYearName()
                )
            },
            minAttendancePercentage = exam.minAttendancePercentage,
            attendanceEvents = attendanceEvents.map { event ->
                AdminExamAttendanceEventResponse(
                    id = event.getId(),
                    serviceId = event.getServiceId(),
                    serviceName = event.getServiceName(),
                    name = event.getName(),
                    eventDate = event.getEventDate(),
                    startTime = event.getStartTime(),
                    endTime = event.getEndTime()
                )
            }
        )
    }

    @Transactional(readOnly = true)
    fun getExamSubmissions(
        examId: Long,
        filterStatus: AdminSubmissionFilterStatus,
        pageable: Pageable
    ): AdminExamSubmissionsResponse {
        val exam = examRepository.findById(examId).orElseThrow { ExamNotFoundException() }

        val statusCounts = examAttemptRepository.countSubmittedByGradingStatus(
            examId = examId,
            submittedStatus = ExamAttemptStatus.SUBMITTED
        ).associate { it.getGradingStatus() to it.getCountValue() }

        val pendingCount = statusCounts[SubmissionGradingStatus.PENDING_MANUAL_REVIEW] ?: 0L
        val gradedCount = (statusCounts[SubmissionGradingStatus.AUTO_GRADED] ?: 0L) +
            (statusCounts[SubmissionGradingStatus.FULLY_GRADED] ?: 0L)
        val totalCount = pendingCount + gradedCount
        val archivedCount = examAttemptRepository.countByExamIdAndAttemptStatusAndArchivedAtIsNotNull(
            examId = examId,
            attemptStatus = ExamAttemptStatus.SUBMITTED
        )

        val archivedFilter = filterStatus == AdminSubmissionFilterStatus.ARCHIVED
        val targetStatuses = when (filterStatus) {
            AdminSubmissionFilterStatus.ALL,
            AdminSubmissionFilterStatus.ARCHIVED -> listOf(
                SubmissionGradingStatus.AUTO_GRADED,
                SubmissionGradingStatus.PENDING_MANUAL_REVIEW,
                SubmissionGradingStatus.FULLY_GRADED
            )
            AdminSubmissionFilterStatus.PENDING_MANUAL_REVIEW -> listOf(SubmissionGradingStatus.PENDING_MANUAL_REVIEW)
            AdminSubmissionFilterStatus.GRADED -> listOf(
                SubmissionGradingStatus.AUTO_GRADED,
                SubmissionGradingStatus.FULLY_GRADED
            )
        }

        val page = examAttemptRepository.findAdminSubmissionsByExamId(
            examId = examId,
            submittedStatus = ExamAttemptStatus.SUBMITTED,
            archived = archivedFilter,
            statuses = targetStatuses,
            pageable = pageable
        )

        val attemptIds = page.content.map { it.getAttemptId() }
        val pendingByAttemptId = if (attemptIds.isEmpty()) {
            emptyMap()
        } else {
            examAnswerRepository.countPendingManualAnswersByAttemptIds(
                attemptIds = attemptIds,
                status = AnswerGradingStatus.PENDING_MANUAL_REVIEW
            ).associate { it.getAttemptId() to it.getPendingCount().toInt() }
        }

        val mappedPage = page.map { row ->
            AdminSubmissionSummaryResponse(
                attemptId = row.getAttemptId(),
                studentId = row.getStudentId(),
                studentName = row.getStudentName(),
                studentImageUrl = resolveProfileImageUrl(row.getStudentImageUrl()),
                submittedAt = row.getSubmittedAt(),
                gradingStatus = row.getGradingStatus(),
                autoGradedScore = row.getAutoGradedScore(),
                manualGradedScore = row.getManualGradedScore(),
                totalScore = row.getTotalScore(),
                maxPossibleScore = row.getMaxPossibleScore(),
                pendingManualQuestionsCount = pendingByAttemptId[row.getAttemptId()] ?: 0,
                appFlavor = row.getAppFlavor(),
                submissionReason = row.getSubmissionReason(),
                examResourceUrl = exam.resourceUrl,
                resourceLinkOpenedAt = row.getResourceLinkOpenedAt(),
                resourceLinkCopiedAt = row.getResourceLinkCopiedAt()
            )
        }

        return AdminExamSubmissionsResponse(
            examId = exam.id,
            examTitle = exam.title,
            totalScore = exam.totalScore,
            totalSubmissions = totalCount,
            pendingReviewCount = pendingCount,
            gradedCount = gradedCount,
            archivedCount = archivedCount,
            submissions = mappedPage
        )
    }

    @Transactional(readOnly = true)
    fun getSubmissionDetail(examId: Long, attemptId: UUID): AdminSubmissionDetailResponse {
        val attempt = examAttemptRepository.findDetailedByIdAndExamId(attemptId, examId)
            ?: throw ExamAttemptNotFoundException()
        if (attempt.attemptStatus != ExamAttemptStatus.SUBMITTED) {
            throw ExamAttemptNotFoundException()
        }
        return buildSubmissionDetailResponse(attempt)
    }

    @Transactional
    fun gradeSubmission(
        adminId: UUID,
        examId: Long,
        attemptId: UUID,
        request: GradeSubmissionRequest
    ): AdminSubmissionDetailResponse {
        val attempt = examAttemptRepository.findDetailedByIdAndExamId(attemptId, examId)
            ?: throw ExamAttemptNotFoundException()
        if (attempt.attemptStatus != ExamAttemptStatus.SUBMITTED) {
            throw ExamAttemptNotFoundException()
        }
        if (attempt.archivedAt != null) {
            throw ExamValidationException("error.exam.attempt_archived")
        }
        if (request.grades.map { it.answerId }.distinct().size != request.grades.size) {
            throw ExamValidationException("error.exam.duplicate_grade_answer")
        }

        val answers = examAnswerRepository.findByAttemptIdOrderByAttemptQuestionQuestionOrderAsc(attemptId)
        val answersById = answers.associateBy { it.id }

        val updatedMap = linkedMapOf<Long, ExamAnswer>()
        val originalMap = linkedMapOf<Long, ExamAnswer>()
        request.grades.forEach { gradeReq ->
            val existingAnswer = answersById[gradeReq.answerId]
                ?: throw ExamAnswerNotFoundException()
            val maxPoints = existingAnswer.attemptQuestion.scaledPoints
            if (gradeReq.earnedPoints.stripTrailingZeros().scale() > 2 ||
                gradeReq.earnedPoints < BigDecimal.ZERO ||
                gradeReq.earnedPoints > maxPoints
            ) {
                throw ExamValidationException("error.exam.invalid_grade_points")
            }
            val normalizedPoints = gradeReq.earnedPoints.setScale(2, RoundingMode.HALF_UP)
            originalMap[existingAnswer.id] = existingAnswer
            updatedMap[existingAnswer.id] = existingAnswer.copy(
                gradingStatus = AnswerGradingStatus.MANUALLY_GRADED,
                isCorrect = normalizedPoints.compareTo(maxPoints) == 0,
                earnedPoints = normalizedPoints,
                graderFeedback = gradeReq.feedback?.trim()?.ifEmpty { null }
            )
        }

        val savedUpdatedAnswers = if (updatedMap.isNotEmpty()) {
            examAnswerRepository.saveAll(updatedMap.values).associateBy { it.id }
        } else {
            emptyMap()
        }

        val mergedAnswers = answers.map { savedUpdatedAnswers[it.id] ?: it }
        val (newGradingStatus, autoScore, newManualScore, newTotalScore) = calculateAttemptScores(mergedAnswers)

        val now = Instant.now()
        val adminRef = userRepository.getReferenceById(adminId)
        val savedAttempt = examAttemptRepository.save(
            attempt.copy(
                gradingStatus = newGradingStatus,
                autoGradedScore = autoScore,
                manualGradedScore = newManualScore,
                totalScore = newTotalScore,
                gradedBy = adminRef,
                gradedAt = now
            )
        )

        val savedLog = examGradingLogRepository.save(
            ExamGradingLog(
                attempt = savedAttempt,
                actionType = GradingActionType.MANUAL_GRADE,
                actor = adminRef,
                previousMaxScore = attempt.maxPossibleScore,
                newMaxScore = savedAttempt.maxPossibleScore,
                previousTotalScore = attempt.totalScore,
                newTotalScore = savedAttempt.totalScore,
                createdAt = now
            )
        )
        val logItems = updatedMap.keys.mapNotNull { answerId ->
            val before = originalMap[answerId] ?: return@mapNotNull null
            val after = savedUpdatedAnswers[answerId] ?: return@mapNotNull null
            ExamGradingLogItem(
                log = savedLog,
                answer = after,
                questionOrder = after.attemptQuestion.questionOrder,
                previousPoints = before.earnedPoints,
                newPoints = after.earnedPoints,
                previousFeedback = before.graderFeedback,
                newFeedback = after.graderFeedback
            )
        }
        if (logItems.isNotEmpty()) {
            examGradingLogItemRepository.saveAll(logItems)
        }

        return buildSubmissionDetailResponse(savedAttempt, mergedAnswers)
    }

    @Transactional
    fun archiveSubmission(
        adminId: UUID,
        examId: Long,
        attemptId: UUID
    ): AdminSubmissionDetailResponse {
        val attempt = examAttemptRepository.findDetailedByIdAndExamId(attemptId, examId)
            ?: throw ExamAttemptNotFoundException()
        if (attempt.attemptStatus != ExamAttemptStatus.SUBMITTED) {
            throw ExamAttemptNotFoundException()
        }
        if (attempt.archivedAt != null) {
            throw ExamValidationException("error.exam.attempt_archived")
        }

        val now = Instant.now()
        val adminRef = userRepository.getReferenceById(adminId)
        val savedAttempt = examAttemptRepository.save(
            attempt.copy(
                archivedAt = now,
                archivedBy = adminRef
            )
        )

        examGradingLogRepository.save(
            ExamGradingLog(
                attempt = savedAttempt,
                actionType = GradingActionType.ARCHIVED,
                actor = adminRef,
                previousMaxScore = savedAttempt.maxPossibleScore,
                newMaxScore = savedAttempt.maxPossibleScore,
                previousTotalScore = savedAttempt.totalScore,
                newTotalScore = savedAttempt.totalScore,
                createdAt = now
            )
        )

        return buildSubmissionDetailResponse(savedAttempt)
    }

    @Transactional
    fun unarchiveSubmission(
        adminId: UUID,
        examId: Long,
        attemptId: UUID
    ): AdminSubmissionDetailResponse {
        val attempt = examAttemptRepository.findDetailedByIdAndExamId(attemptId, examId)
            ?: throw ExamAttemptNotFoundException()
        if (attempt.attemptStatus != ExamAttemptStatus.SUBMITTED) {
            throw ExamAttemptNotFoundException()
        }
        if (examAttemptRepository.existsByExamIdAndUserIdAndArchivedAtIsNull(examId, attempt.user.id)) {
            throw ExamValidationException("error.exam.active_attempt_exists")
        }

        val now = Instant.now()
        val adminRef = userRepository.getReferenceById(adminId)
        val savedAttempt = examAttemptRepository.save(
            attempt.copy(
                archivedAt = null,
                archivedBy = null
            )
        )

        examGradingLogRepository.save(
            ExamGradingLog(
                attempt = savedAttempt,
                actionType = GradingActionType.UNARCHIVED,
                actor = adminRef,
                previousMaxScore = savedAttempt.maxPossibleScore,
                newMaxScore = savedAttempt.maxPossibleScore,
                previousTotalScore = savedAttempt.totalScore,
                newTotalScore = savedAttempt.totalScore,
                createdAt = now
            )
        )

        return buildSubmissionDetailResponse(savedAttempt)
    }

    @Transactional
    fun updateAttemptMaxScore(
        adminId: UUID,
        examId: Long,
        attemptId: UUID,
        request: UpdateAttemptMaxScoreRequest
    ): AdminSubmissionDetailResponse {
        val attempt = examAttemptRepository.findDetailedByIdAndExamId(attemptId, examId)
            ?: throw ExamAttemptNotFoundException()
        if (attempt.attemptStatus != ExamAttemptStatus.SUBMITTED) {
            throw ExamAttemptNotFoundException()
        }
        if (attempt.archivedAt != null) {
            throw ExamValidationException("error.exam.attempt_archived")
        }
        if (request.maxPossibleScore <= BigDecimal.ZERO || request.maxPossibleScore.stripTrailingZeros().scale() > 2) {
            throw ExamValidationException("error.exam.invalid_max_score")
        }

        val newMaxScore = request.maxPossibleScore.setScale(2, RoundingMode.HALF_UP)
        val attemptQuestions = examAttemptQuestionRepository.findByAttemptIdOrderByQuestionOrderAsc(attemptId)
        val answers = examAnswerRepository.findByAttemptIdOrderByAttemptQuestionQuestionOrderAsc(attemptId)

        val oldScaledByAqId = attemptQuestions.associate { it.id to it.scaledPoints }
        val distributedScores = ScoreDistributor.distribute(
            totalScore = newMaxScore,
            weights = attemptQuestions.map { it.basePointsSnapshot }
        )
        val updatedQuestions = attemptQuestions.mapIndexed { index, aq ->
            aq.copy(scaledPoints = distributedScores[index])
        }
        val savedQuestions = if (updatedQuestions.isEmpty()) {
            emptyList()
        } else {
            examAttemptQuestionRepository.saveAll(updatedQuestions)
        }
        val savedAqById = savedQuestions.associateBy { it.id }

        val updatedAnswers = answers.map { answer ->
            val oldScaled = oldScaledByAqId[answer.attemptQuestion.id] ?: answer.attemptQuestion.scaledPoints
            val updatedAq = savedAqById[answer.attemptQuestion.id] ?: answer.attemptQuestion
            val newScaled = updatedAq.scaledPoints
            val oldEarned = answer.earnedPoints
            val newEarned = if (oldEarned != null && oldScaled > BigDecimal.ZERO) {
                oldEarned.multiply(newScaled)
                    .divide(oldScaled, 2, RoundingMode.HALF_UP)
                    .coerceIn(BigDecimal.ZERO, newScaled)
            } else {
                oldEarned
            }
            val newIsCorrect = if (newEarned != null) {
                newEarned.compareTo(newScaled) == 0
            } else {
                answer.isCorrect
            }
            answer.copy(
                attemptQuestion = updatedAq,
                earnedPoints = newEarned,
                isCorrect = newIsCorrect
            )
        }
        val savedAnswers = if (updatedAnswers.isEmpty()) {
            emptyList()
        } else {
            examAnswerRepository.saveAll(updatedAnswers)
        }

        val (newGradingStatus, autoScore, newManualScore, newTotalScore) = calculateAttemptScores(savedAnswers)
        val now = Instant.now()
        val adminRef = userRepository.getReferenceById(adminId)
        val savedAttempt = examAttemptRepository.save(
            attempt.copy(
                maxPossibleScore = newMaxScore,
                gradingStatus = newGradingStatus,
                autoGradedScore = autoScore,
                manualGradedScore = newManualScore,
                totalScore = newTotalScore
            )
        )

        val savedLog = examGradingLogRepository.save(
            ExamGradingLog(
                attempt = savedAttempt,
                actionType = GradingActionType.MAX_SCORE_RESCALED,
                actor = adminRef,
                previousMaxScore = attempt.maxPossibleScore,
                newMaxScore = newMaxScore,
                previousTotalScore = attempt.totalScore,
                newTotalScore = savedAttempt.totalScore,
                createdAt = now
            )
        )
        val originalById = answers.associateBy { it.id }
        val logItems = savedAnswers.mapNotNull { after ->
            val before = originalById[after.id] ?: return@mapNotNull null
            ExamGradingLogItem(
                log = savedLog,
                answer = after,
                questionOrder = after.attemptQuestion.questionOrder,
                previousPoints = before.earnedPoints,
                newPoints = after.earnedPoints,
                previousFeedback = before.graderFeedback,
                newFeedback = after.graderFeedback
            )
        }
        if (logItems.isNotEmpty()) {
            examGradingLogItemRepository.saveAll(logItems)
        }

        return buildSubmissionDetailResponse(savedAttempt, savedAnswers)
    }

    @Transactional(readOnly = true)
    fun getSubmissionGradingHistory(
        examId: Long,
        attemptId: UUID,
        pageable: Pageable
    ): Page<AdminGradingLogResponse> {
        if (!examAttemptRepository.existsByIdAndExamId(attemptId, examId)) {
            throw ExamAttemptNotFoundException()
        }
        val logsPage = examGradingLogRepository.findProjectionsByAttemptIdOrderByCreatedAtDescIdDesc(attemptId, pageable)
        val logIds = logsPage.content.map { it.getId() }
        val itemsByLogId = if (logIds.isEmpty()) {
            emptyMap()
        } else {
            examGradingLogItemRepository.findProjectionsByLogIdInOrderByLogIdAscQuestionOrderAsc(logIds)
                .groupBy { it.getLogId() }
        }
        return logsPage.map { log ->
            AdminGradingLogResponse(
                id = log.getId(),
                actionType = log.getActionType(),
                actorName = log.getActorName(),
                previousMaxScore = log.getPreviousMaxScore(),
                newMaxScore = log.getNewMaxScore(),
                previousTotalScore = log.getPreviousTotalScore(),
                newTotalScore = log.getNewTotalScore(),
                createdAt = log.getCreatedAt(),
                items = itemsByLogId[log.getId()].orEmpty().map { item ->
                    AdminGradingLogItemResponse(
                        id = item.getId(),
                        answerId = item.getAnswerId(),
                        questionOrder = item.getQuestionOrder(),
                        previousPoints = item.getPreviousPoints(),
                        newPoints = item.getNewPoints(),
                        previousFeedback = item.getPreviousFeedback(),
                        newFeedback = item.getNewFeedback()
                    )
                }
            )
        }
    }

    private fun calculateAttemptScores(
        answers: List<ExamAnswer>
    ): AttemptScoreSummary {
        val pendingCount = answers.count { it.gradingStatus == AnswerGradingStatus.PENDING_MANUAL_REVIEW }
        val autoScore = answers
            .filter { it.gradingStatus == AnswerGradingStatus.AUTO_GRADED }
            .fold(BigDecimal.ZERO) { acc, ans -> acc.add(ans.earnedPoints ?: BigDecimal.ZERO) }
        val manualAnswers = answers.filter { it.gradingStatus == AnswerGradingStatus.MANUALLY_GRADED }
        val manualScore = manualAnswers.fold(BigDecimal.ZERO) { acc, ans ->
            acc.add(ans.earnedPoints ?: BigDecimal.ZERO)
        }
        val hasManualTypeOrEdited = manualAnswers.isNotEmpty() || pendingCount > 0

        val newGradingStatus = when {
            pendingCount > 0 -> SubmissionGradingStatus.PENDING_MANUAL_REVIEW
            hasManualTypeOrEdited -> SubmissionGradingStatus.FULLY_GRADED
            else -> SubmissionGradingStatus.AUTO_GRADED
        }
        val newTotalScore = if (pendingCount == 0) autoScore.add(manualScore) else null
        val newManualScore = if (manualAnswers.isNotEmpty()) manualScore else null
        return AttemptScoreSummary(
            gradingStatus = newGradingStatus,
            autoGradedScore = autoScore,
            manualGradedScore = newManualScore,
            totalScore = newTotalScore
        )
    }

    private fun buildSubmissionDetailResponse(
        attempt: ExamAttempt,
        preloadedAnswers: List<ExamAnswer>? = null
    ): AdminSubmissionDetailResponse {
        val answers = preloadedAnswers
            ?: examAnswerRepository.findByAttemptIdOrderByAttemptQuestionQuestionOrderAsc(attempt.id)

        val questionIds = answers.map { it.question.id }.distinct()
        val answerIds = answers.map { it.id }

        val optionsByQuestionId = if (questionIds.isEmpty()) {
            emptyMap()
        } else {
            questionBankOptionRepository.findByQuestionIdInOrderByQuestionIdAscDisplayOrderAsc(questionIds)
                .groupBy { it.question.id }
        }

        val acceptedByQuestionId = if (questionIds.isEmpty()) {
            emptyMap()
        } else {
            questionBankAcceptedAnswerRepository.findByQuestionIdInOrderByQuestionIdAscBlankIndexAscIdAsc(questionIds)
                .groupBy { it.question.id }
        }

        val selectionsByAnswerId = if (answerIds.isEmpty()) {
            emptyMap()
        } else {
            examAnswerSelectionRepository.findByAnswerIdInOrderByIdAsc(answerIds)
                .groupBy { it.answer.id }
        }

        val answerDtos = answers.map { answer ->
            val q = answer.question
            val qOptions = optionsByQuestionId[q.id].orEmpty()
            val qAccepted = acceptedByQuestionId[q.id].orEmpty()
            val aSelections = selectionsByAnswerId[answer.id].orEmpty()

            AdminSubmissionAnswerDetailResponse(
                answerId = answer.id,
                questionId = q.id,
                questionOrder = answer.attemptQuestion.questionOrder,
                questionType = q.questionType,
                difficulty = q.difficulty,
                questionText = q.questionText,
                questionImageUrl = examMediaStorageService.toPublicUrl(q.imageUrl),
                maxPoints = answer.attemptQuestion.scaledPoints,
                isAutoGraded = q.isAutoGraded,
                gradingStatus = answer.gradingStatus,
                isCorrect = answer.isCorrect,
                earnedPoints = answer.earnedPoints,
                graderFeedback = answer.graderFeedback,
                studentAnswerText = answer.answerText,
                studentSelectedBoolean = answer.selectedBoolean,
                correctBoolean = q.correctBoolean,
                acceptedAnswers = if (q.questionType == QuestionType.SHORT_ANSWER) {
                    qAccepted.map { it.acceptedText }
                } else {
                    emptyList()
                },
                options = buildOptionReviews(q.questionType, qOptions, aSelections),
                blankReviews = buildBlankReviews(q.questionType, q.questionText, qAccepted, aSelections),
                fileUrl = examMediaStorageService.toPublicUrl(answer.fileUrl),
                fileName = answer.fileName,
                fileMimeType = answer.fileMimeType,
                fileSizeBytes = answer.fileSizeBytes,
                audioDurationSeconds = answer.audioDurationSeconds
            )
        }

        return AdminSubmissionDetailResponse(
            attemptId = attempt.id,
            examId = attempt.exam.id,
            examTitle = attempt.exam.title,
            studentId = attempt.user.id,
            studentName = attempt.user.displayName,
            studentImageUrl = resolveProfileImageUrl(attempt.user.imageUrl),
            appFlavor = attempt.appFlavor,
            submissionReason = attempt.submissionReason,
            submittedAt = attempt.submittedAt ?: attempt.startedAt,
            gradingStatus = attempt.gradingStatus ?: SubmissionGradingStatus.AUTO_GRADED,
            autoGradedScore = attempt.autoGradedScore,
            manualGradedScore = attempt.manualGradedScore,
            totalScore = attempt.totalScore,
            maxPossibleScore = attempt.maxPossibleScore,
            gradedByName = attempt.gradedBy?.displayName,
            gradedAt = attempt.gradedAt,
            isArchived = attempt.archivedAt != null,
            archivedAt = attempt.archivedAt,
            archivedByName = attempt.archivedBy?.displayName,
            examResourceUrl = attempt.exam.resourceUrl,
            resourceLinkOpenedAt = attempt.resourceLinkOpenedAt,
            resourceLinkCopiedAt = attempt.resourceLinkCopiedAt,
            answers = answerDtos
        )
    }

    private fun buildOptionReviews(
        questionType: QuestionType,
        options: List<QuestionBankOption>,
        selections: List<ExamAnswerSelection>
    ): List<AdminAnswerOptionReviewResponse> {
        if (options.isEmpty()) return emptyList()
        val selectionByOptionId = selections.mapNotNull { sel ->
            sel.option?.id?.let { it to sel }
        }.toMap()

        return options.map { opt ->
            val selection = selectionByOptionId[opt.id]
            AdminAnswerOptionReviewResponse(
                id = opt.id,
                optionText = opt.optionText,
                matchText = opt.matchText,
                correctOrder = opt.correctOrder,
                isCorrectOption = opt.isCorrect,
                wasSelectedByStudent = selection != null &&
                    (questionType == QuestionType.MULTIPLE_CHOICE_SINGLE ||
                        questionType == QuestionType.MULTIPLE_CHOICE_MULTI),
                studentMatchedText = selection?.matchedOption?.matchText,
                studentOrder = selection?.selectedOrder,
                isItemCorrect = selection?.isItemCorrect
            )
        }
    }

    private fun buildBlankReviews(
        questionType: QuestionType,
        questionText: String,
        acceptedAnswers: List<QuestionBankAcceptedAnswer>,
        selections: List<ExamAnswerSelection>
    ): List<AdminBlankAnswerReviewResponse> {
        if (questionType != QuestionType.FILL_IN_THE_BLANK) return emptyList()
        val blankIndices = textNormalizer.extractBlankIndices(questionText)
        val selectionByBlank = selections.mapNotNull { sel ->
            sel.blankIndex?.let { it to sel }
        }.toMap()
        val acceptedByBlank = acceptedAnswers.groupBy { it.blankIndex }

        return blankIndices.map { blankIdx ->
            val sel = selectionByBlank[blankIdx]
            AdminBlankAnswerReviewResponse(
                blankIndex = blankIdx,
                studentText = sel?.blankText.orEmpty(),
                acceptedAnswers = acceptedByBlank[blankIdx].orEmpty().map { it.acceptedText },
                isItemCorrect = sel?.isItemCorrect
            )
        }
    }

    private fun resolveProfileImageUrl(rawImageUrl: String?): String? {
        val trimmed = rawImageUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed
        }
        val relative = if (trimmed.contains('/')) trimmed else "$profileImageDirectory/$trimmed"
        return examMediaStorageService.toPublicUrl(relative)
    }

    private fun resolveAdminExamStatus(startAt: Instant, endAt: Instant, now: Instant): AdminExamStatus {
        return when {
            now.isBefore(startAt) -> AdminExamStatus.UPCOMING
            now.isAfter(endAt) -> AdminExamStatus.ENDED
            else -> AdminExamStatus.ACTIVE
        }
    }

    private fun normalizeAndValidateResourceUrl(rawUrl: String?): String? {
        val trimmed = rawUrl?.trim()?.ifEmpty { null } ?: return null
        if (trimmed.length > MAX_RESOURCE_URL_LENGTH) {
            throw ExamValidationException("error.exam.invalid_resource_url")
        }
        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            throw ExamValidationException("error.exam.invalid_resource_url")
        }
        val scheme = uri.scheme?.lowercase()
        val host = uri.host
        if ((scheme != "http" && scheme != "https") || host.isNullOrBlank()) {
            throw ExamValidationException("error.exam.invalid_resource_url")
        }
        return trimmed
    }

    companion object {
        private const val MAX_RESOURCE_URL_LENGTH = 2048
    }
}
