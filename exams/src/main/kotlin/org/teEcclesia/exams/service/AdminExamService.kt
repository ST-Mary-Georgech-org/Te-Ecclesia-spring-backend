package org.teEcclesia.exams.service

import org.springframework.beans.factory.annotation.Value
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.teEcclesia.exams.api.dto.request.CreateExamRequest
import org.teEcclesia.exams.api.dto.request.GradeSubmissionRequest
import org.teEcclesia.exams.api.dto.response.AdminAnswerOptionReviewResponse
import org.teEcclesia.exams.api.dto.response.AdminBlankAnswerReviewResponse
import org.teEcclesia.exams.api.dto.response.AdminBlueprintRuleResponse
import org.teEcclesia.exams.api.dto.response.AdminExamDetailResponse
import org.teEcclesia.exams.api.dto.response.AdminExamSubmissionsResponse
import org.teEcclesia.exams.api.dto.response.AdminExamSummaryResponse
import org.teEcclesia.exams.api.dto.response.AdminPinnedQuestionResponse
import org.teEcclesia.exams.api.dto.response.AdminSubmissionAnswerDetailResponse
import org.teEcclesia.exams.api.dto.response.AdminSubmissionDetailResponse
import org.teEcclesia.exams.api.dto.response.AdminSubmissionSummaryResponse
import org.teEcclesia.exams.api.dto.response.DeaconsSchoolLevelExamCountResponse
import org.teEcclesia.exams.engine.BlueprintRuleInput
import org.teEcclesia.exams.engine.ExamBlueprintValidator
import org.teEcclesia.exams.engine.PinnedQuestionInput
import org.teEcclesia.exams.engine.TextNormalizer
import org.teEcclesia.exams.entity.Exam
import org.teEcclesia.exams.entity.ExamAnswer
import org.teEcclesia.exams.entity.ExamAnswerSelection
import org.teEcclesia.exams.entity.ExamAttempt
import org.teEcclesia.exams.entity.ExamBlueprintRule
import org.teEcclesia.exams.entity.ExamPinnedQuestion
import org.teEcclesia.exams.entity.QuestionBankAcceptedAnswer
import org.teEcclesia.exams.entity.QuestionBankOption
import org.teEcclesia.exams.entity.enums.AdminExamStatus
import org.teEcclesia.exams.entity.enums.AdminSubmissionFilterStatus
import org.teEcclesia.exams.entity.enums.AnswerGradingStatus
import org.teEcclesia.exams.entity.enums.ExamAttemptStatus
import org.teEcclesia.exams.entity.enums.QuestionType
import org.teEcclesia.exams.entity.enums.SubmissionGradingStatus
import org.teEcclesia.exams.exception.ExamAnswerNotFoundException
import org.teEcclesia.exams.exception.ExamAttemptNotFoundException
import org.teEcclesia.exams.exception.ExamNotFoundException
import org.teEcclesia.exams.exception.ExamValidationException
import org.teEcclesia.exams.exception.QuestionTopicNotFoundException
import org.teEcclesia.exams.repository.ExamAnswerRepository
import org.teEcclesia.exams.repository.ExamAnswerSelectionRepository
import org.teEcclesia.exams.repository.ExamAttemptRepository
import org.teEcclesia.exams.repository.ExamBlueprintRuleRepository
import org.teEcclesia.exams.repository.ExamPinnedQuestionRepository
import org.teEcclesia.exams.repository.ExamRepository
import org.teEcclesia.exams.repository.QuestionBankAcceptedAnswerRepository
import org.teEcclesia.exams.repository.QuestionBankOptionRepository
import org.teEcclesia.exams.repository.QuestionBankRepository
import org.teEcclesia.exams.repository.QuestionTopicRepository
import org.teEcclesia.identity.exception.ResourceNotFoundException
import org.teEcclesia.identity.repository.DeaconsSchoolLevelRepository
import org.teEcclesia.identity.repository.DeaconsSchoolYearRepository
import org.teEcclesia.identity.repository.UserRepository
import org.teEcclesia.storage.service.ExamMediaStorageService
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID
import kotlin.collections.map

@Service
class AdminExamService(
    private val examRepository: ExamRepository,
    private val examBlueprintRuleRepository: ExamBlueprintRuleRepository,
    private val examPinnedQuestionRepository: ExamPinnedQuestionRepository,
    private val examAttemptRepository: ExamAttemptRepository,
    private val examAnswerRepository: ExamAnswerRepository,
    private val examAnswerSelectionRepository: ExamAnswerSelectionRepository,
    private val questionTopicRepository: QuestionTopicRepository,
    private val questionBankRepository: QuestionBankRepository,
    private val questionBankOptionRepository: QuestionBankOptionRepository,
    private val questionBankAcceptedAnswerRepository: QuestionBankAcceptedAnswerRepository,
    private val levelRepository: DeaconsSchoolLevelRepository,
    private val yearRepository: DeaconsSchoolYearRepository,
    private val userRepository: UserRepository,
    private val examBlueprintValidator: ExamBlueprintValidator,
    private val examMediaStorageService: ExamMediaStorageService,
    private val textNormalizer: TextNormalizer,
    @param:Value("\${identity.resources.profile-image-directory:profile}") private val profileImageDirectory: String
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
                shuffleQuestions = exam.getShuffleQuestions(),
                targetYearIds = targetYearsMap[exam.getId()].orEmpty(),
                startAt = exam.getStartAt(),
                endAt = exam.getEndAt(),
                status = resolveAdminExamStatus(exam.getStartAt(), exam.getEndAt(), now),
                questionCount = totalQuestions,
                submissionCount = stats?.getSubmissionCount()?.toInt() ?: 0,
                pendingReviewCount = stats?.getPendingReviewCount()?.toInt() ?: 0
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
        if (!levelRepository.existsById(request.levelId)) {
            throw ResourceNotFoundException("error.deacons_level_not_found")
        }

        val targetYears = yearRepository.findAllById(distinctYearIds).toSet()
        if (targetYears.size != distinctYearIds.size) {
            throw ResourceNotFoundException("error.deacons_year_not_found")
        }

        val topicIdsNeeded = (listOfNotNull(request.defaultTopicId) + request.blueprintRules.mapNotNull { it.topicId }).distinct()
        val topicsById = if (topicIdsNeeded.isEmpty()) {
            emptyMap()
        } else {
            val found = questionTopicRepository.findByLevelIdOrderByNameAsc(request.levelId)
                .filter { it.id in topicIdsNeeded }
                .associateBy { it.id }
            if (found.size != topicIdsNeeded.size) {
                throw QuestionTopicNotFoundException()
            }
            found
        }

        val activePool = questionBankRepository.findActiveWithTopicByLevelId(request.levelId)
        val ruleInputs = request.blueprintRules.map {
            BlueprintRuleInput(
                topicId = it.topicId,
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

        val levelRef = levelRepository.getReferenceById(request.levelId)
        val userRef = userRepository.getReferenceById(creatorId)
        val defaultTopic = request.defaultTopicId?.let { topicsById[it] }

        val exam = examRepository.save(
            Exam(
                title = request.title.trim(),
                description = request.description?.trim()?.ifEmpty { null },
                level = levelRef,
                defaultTopic = defaultTopic,
                targetYears = targetYears,
                totalScore = request.totalScore,
                shuffleQuestions = request.shuffleQuestions,
                startAt = request.startAt,
                endAt = request.endAt,
                createdBy = userRef
            )
        )

        val ruleEntities = request.blueprintRules.map { rule ->
            ExamBlueprintRule(
                exam = exam,
                topic = rule.topicId?.let { topicsById[it] },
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

        val activeById = activePool.associateBy { it.id }
        val pinnedEntities = request.pinnedQuestions.map { pinned ->
            ExamPinnedQuestion(
                exam = exam,
                question = activeById[pinned.questionId]!!,
                displayOrder = pinned.displayOrder
            )
        }
        val savedPinned = if (pinnedEntities.isEmpty()) {
            emptyList()
        } else {
            examPinnedQuestionRepository.saveAll(pinnedEntities)
        }

        val now = Instant.now()
        return AdminExamDetailResponse(
            id = exam.id,
            title = exam.title,
            description = exam.description,
            levelId = exam.level.id,
            defaultTopicId = defaultTopic?.id,
            defaultTopicName = defaultTopic?.name,
            totalScore = exam.totalScore,
            shuffleQuestions = exam.shuffleQuestions,
            targetYearIds = targetYears.map { it.id },
            startAt = exam.startAt,
            endAt = exam.endAt,
            status = resolveAdminExamStatus(exam.startAt, exam.endAt, now),
            blueprintRules = savedRules.sortedBy { it.displayOrder }.map { rule ->
                AdminBlueprintRuleResponse(
                    id = rule.id,
                    topicId = rule.topic?.id,
                    topicName = rule.topic?.name,
                    questionType = rule.questionType,
                    difficulty = rule.difficulty,
                    questionCount = rule.questionCount,
                    displayOrder = rule.displayOrder
                )
            },
            pinnedQuestions = savedPinned.sortedBy { it.displayOrder }.map { pinned ->
                AdminPinnedQuestionResponse(
                    id = pinned.id,
                    questionId = pinned.question.id,
                    questionText = pinned.question.questionText,
                    questionType = pinned.question.questionType,
                    difficulty = pinned.question.difficulty,
                    basePoints = pinned.question.basePoints,
                    displayOrder = pinned.displayOrder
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
        val exam = examRepository.findDetailedById(examId) ?: throw ExamNotFoundException()

        val statusCounts = examAttemptRepository.countSubmittedByGradingStatus(
            examId = examId,
            submittedStatus = ExamAttemptStatus.SUBMITTED
        ).associate { it.getGradingStatus() to it.getCountValue() }

        val pendingCount = statusCounts[SubmissionGradingStatus.PENDING_MANUAL_REVIEW] ?: 0L
        val gradedCount = (statusCounts[SubmissionGradingStatus.AUTO_GRADED] ?: 0L) +
            (statusCounts[SubmissionGradingStatus.FULLY_GRADED] ?: 0L)
        val totalCount = pendingCount + gradedCount

        val targetStatuses = when (filterStatus) {
            AdminSubmissionFilterStatus.ALL -> listOf(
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
                appFlavor = row.getAppFlavor()
            )
        }

        return AdminExamSubmissionsResponse(
            examId = exam.id,
            examTitle = exam.title,
            totalScore = exam.totalScore,
            totalSubmissions = totalCount,
            pendingReviewCount = pendingCount,
            gradedCount = gradedCount,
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

        val answers = examAnswerRepository.findByAttemptIdOrderByAttemptQuestionQuestionOrderAsc(attemptId)
        val answersById = answers.associateBy { it.id }

        val updatedMap = mutableMapOf<Long, ExamAnswer>()
        request.grades.forEach { gradeReq ->
            val existingAnswer = answersById[gradeReq.answerId]
                ?: throw ExamAnswerNotFoundException()
            val maxPoints = existingAnswer.attemptQuestion.scaledPoints
            if (gradeReq.earnedPoints < BigDecimal.ZERO || gradeReq.earnedPoints > maxPoints) {
                throw ExamValidationException("error.exam.invalid_grade_points")
            }
            updatedMap[existingAnswer.id] = existingAnswer.copy(
                gradingStatus = AnswerGradingStatus.MANUALLY_GRADED,
                isCorrect = gradeReq.earnedPoints > BigDecimal.ZERO,
                earnedPoints = gradeReq.earnedPoints,
                graderFeedback = gradeReq.feedback?.trim()?.ifEmpty { null }
            )
        }

        if (updatedMap.isNotEmpty()) {
            examAnswerRepository.saveAll(updatedMap.values)
        }

        val mergedAnswers = answers.map { updatedMap[it.id] ?: it }
        val pendingCount = mergedAnswers.count { it.gradingStatus == AnswerGradingStatus.PENDING_MANUAL_REVIEW }
        val autoScore = mergedAnswers
            .filter { it.gradingStatus == AnswerGradingStatus.AUTO_GRADED }
            .fold(BigDecimal.ZERO) { acc, ans -> acc.add(ans.earnedPoints ?: BigDecimal.ZERO) }
        val manualAnswers = mergedAnswers.filter { it.gradingStatus == AnswerGradingStatus.MANUALLY_GRADED }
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

        val adminUser = userRepository.findById(adminId).orElseThrow {
            ResourceNotFoundException("error.user.not_found")
        }
        val savedAttempt = examAttemptRepository.save(
            attempt.copy(
                gradingStatus = newGradingStatus,
                autoGradedScore = autoScore,
                manualGradedScore = newManualScore,
                totalScore = newTotalScore,
                gradedBy = adminUser,
                gradedAt = Instant.now()
            )
        )
        return buildSubmissionDetailResponse(savedAttempt, mergedAnswers)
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
            submittedAt = attempt.submittedAt ?: attempt.startedAt,
            gradingStatus = attempt.gradingStatus ?: SubmissionGradingStatus.AUTO_GRADED,
            autoGradedScore = attempt.autoGradedScore,
            manualGradedScore = attempt.manualGradedScore,
            totalScore = attempt.totalScore,
            maxPossibleScore = attempt.maxPossibleScore,
            gradedByName = attempt.gradedBy?.displayName,
            gradedAt = attempt.gradedAt,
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
}
