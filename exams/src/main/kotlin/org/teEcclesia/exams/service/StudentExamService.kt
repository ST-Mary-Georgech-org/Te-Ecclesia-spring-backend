package org.teEcclesia.exams.service

import org.springframework.dao.DataIntegrityViolationException
import org.springframework.data.domain.Page
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.Pageable
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionOperations
import org.springframework.web.multipart.MultipartFile
import org.teEcclesia.exams.api.dto.request.SubmitAnswerRequest
import org.teEcclesia.exams.api.dto.request.SubmitExamRequest
import org.teEcclesia.exams.api.dto.response.ExamMediaUploadResponse
import org.teEcclesia.exams.api.dto.response.ExamSubmissionResponse
import org.teEcclesia.exams.api.dto.response.StudentExamBlockInfoResponse
import org.teEcclesia.exams.api.dto.response.StudentExamSummaryResponse
import org.teEcclesia.exams.api.dto.response.TakeExamResponse
import org.teEcclesia.exams.engine.AppFlavorParser
import org.teEcclesia.exams.engine.ExamAllowedFileTypes
import org.teEcclesia.exams.engine.ExamAttemptSampler
import org.teEcclesia.exams.engine.ExamAutoGrader
import org.teEcclesia.exams.engine.ExamBlockEvaluator
import org.teEcclesia.exams.engine.ExamQuestionResponseMapper
import org.teEcclesia.exams.engine.QuestionPoolCandidate
import org.teEcclesia.exams.entity.Exam
import org.teEcclesia.exams.entity.ExamAnswer
import org.teEcclesia.exams.entity.ExamAnswerSelection
import org.teEcclesia.exams.entity.ExamAttempt
import org.teEcclesia.exams.entity.ExamAttemptQuestion
import org.teEcclesia.exams.entity.ExamGradingLog
import org.teEcclesia.exams.entity.ExamGradingLogItem
import org.teEcclesia.exams.entity.enums.AnswerGradingStatus
import org.teEcclesia.exams.entity.enums.AppFlavor
import org.teEcclesia.exams.entity.enums.ExamAttemptStatus
import org.teEcclesia.exams.entity.enums.ExamSubmissionReason
import org.teEcclesia.exams.entity.enums.GradingActionType
import org.teEcclesia.exams.entity.enums.QuestionType
import org.teEcclesia.exams.entity.enums.StudentExamStatus
import org.teEcclesia.exams.entity.enums.SubmissionGradingStatus
import org.teEcclesia.exams.exception.BankQuestionNotFoundException
import org.teEcclesia.exams.exception.ExamAlreadySubmittedException
import org.teEcclesia.exams.exception.ExamAttemptNotFoundException
import org.teEcclesia.exams.exception.ExamBlockedException
import org.teEcclesia.exams.exception.ExamEndedException
import org.teEcclesia.exams.exception.ExamNotEligibleException
import org.teEcclesia.exams.exception.ExamNotFoundException
import org.teEcclesia.exams.exception.ExamNotStartedException
import org.teEcclesia.exams.exception.ExamValidationException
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
import org.teEcclesia.identity.attendance.repository.EventAttendeeRepository
import org.teEcclesia.identity.entity.User
import org.teEcclesia.identity.exception.ResourceNotFoundException
import org.teEcclesia.identity.repository.UserRepository
import org.teEcclesia.storage.service.ExamMediaCategory
import org.teEcclesia.storage.service.ExamMediaStorageService
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

@Service
class StudentExamService(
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
    private val questionBankRepository: QuestionBankRepository,
    private val questionBankOptionRepository: QuestionBankOptionRepository,
    private val questionBankAcceptedAnswerRepository: QuestionBankAcceptedAnswerRepository,
    private val userRepository: UserRepository,
    private val eventAttendeeRepository: EventAttendeeRepository,
    private val examBlockEvaluator: ExamBlockEvaluator,
    private val examAttemptSampler: ExamAttemptSampler,
    private val examAutoGrader: ExamAutoGrader,
    private val examQuestionResponseMapper: ExamQuestionResponseMapper,
    private val examMediaStorageService: ExamMediaStorageService,
    private val transactionOperations: TransactionOperations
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
            examAttemptRepository.findSubmittedExamIdsByUser(
                userId = studentId,
                examIds = examIds,
                submittedStatus = ExamAttemptStatus.SUBMITTED
            )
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

        val manuallyBlockedExamIds = if (examIds.isEmpty()) {
            emptySet()
        } else {
            examBlockedUserRepository.findBlockedExamIdsByExamIdInAndUserId(examIds, studentId)
        }

        val attendanceEventsByExamId = if (examIds.isEmpty()) {
            emptyMap()
        } else {
            examAttendanceEventRepository.findByExamIdIn(examIds)
                .groupBy({ it.exam.id }, { it.eventId })
        }

        val allRequiredEventIds = attendanceEventsByExamId.values.flatten().distinct()
        val attendedEventIds = if (allRequiredEventIds.isEmpty()) {
            emptySet()
        } else {
            eventAttendeeRepository.findAttendedEventIdsByUserIdAndEventIdIn(studentId, allRequiredEventIds)
        }

        val now = Instant.now()
        return examsPage.map { exam ->
            val isSubmitted = submittedExamIds.contains(exam.id)
            val blockEvaluation = if (isSubmitted) {
                null
            } else {
                examBlockEvaluator.evaluate(
                    manuallyBlocked = manuallyBlockedExamIds.contains(exam.id),
                    minAttendancePercentage = exam.minAttendancePercentage,
                    requiredEventIds = attendanceEventsByExamId[exam.id].orEmpty(),
                    attendedEventIds = attendedEventIds
                )
            }

            val status = when {
                isSubmitted -> StudentExamStatus.SUBMITTED
                blockEvaluation?.blocked == true -> StudentExamStatus.BLOCKED
                now.isBefore(exam.startAt) -> StudentExamStatus.UPCOMING
                now.isAfter(exam.endAt) -> StudentExamStatus.MISSED
                else -> StudentExamStatus.ACTIVE
            }

            val blockInfo = if (status == StudentExamStatus.BLOCKED && blockEvaluation?.reason != null) {
                StudentExamBlockInfoResponse(
                    reason = blockEvaluation.reason,
                    requiredAttendancePercentage = blockEvaluation.requiredAttendancePercentage,
                    actualAttendancePercentage = blockEvaluation.actualAttendancePercentage,
                    attendedEventsCount = blockEvaluation.attendedEventsCount,
                    requiredEventsCount = blockEvaluation.requiredEventsCount
                )
            } else {
                null
            }

            val totalQuestions = (ruleCountMap[exam.id] ?: 0) + (pinnedCountMap[exam.id] ?: 0)
            StudentExamSummaryResponse(
                id = exam.id,
                title = exam.title,
                description = exam.description,
                totalScore = exam.totalScore,
                startAt = exam.startAt,
                endAt = exam.endAt,
                status = status,
                questionCount = totalQuestions,
                blockInfo = blockInfo
            )
        }
    }

    fun getExamDetailsForSolving(
        studentId: UUID,
        examId: Long,
        appFlavorHeader: String?
    ): TakeExamResponse {
        val now = Instant.now()
        val appFlavor = AppFlavorParser.parse(appFlavorHeader)

        return try {
            executeInTransaction {
                loadOrCreateAttemptForSolving(studentId, examId, appFlavor, now)
            }
        } catch (_: DataIntegrityViolationException) {
            executeInTransaction {
                loadExistingAttemptForSolving(studentId, examId, now)
            }
        }
    }

    private fun loadOrCreateAttemptForSolving(
        studentId: UUID,
        examId: Long,
        appFlavor: AppFlavor,
        now: Instant
    ): TakeExamResponse {
        val (exam, _) = loadAndValidateActiveExamForStudent(studentId, examId, now)

        val existingAttempt = examAttemptRepository.findByExamIdAndUserIdAndArchivedAtIsNull(examId, studentId)
        val (attempt, attemptQuestions) = if (existingAttempt != null) {
            if (existingAttempt.attemptStatus == ExamAttemptStatus.SUBMITTED) {
                throw ExamAlreadySubmittedException()
            }
            val lockedQuestions = examAttemptQuestionRepository.findByAttemptIdOrderByQuestionOrderAsc(existingAttempt.id)
            existingAttempt to lockedQuestions
        } else {
            val rules = examBlueprintRuleRepository.findByExamIdOrderByDisplayOrderAsc(examId)
            val pinned = examPinnedQuestionRepository.findByExamIdOrderByDisplayOrderAsc(examId)
            val activePool = questionBankRepository.findActivePoolCandidatesByLevelId(exam.level.id).map {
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
            val seenRootIds = examAttemptQuestionRepository.findSeenRootQuestionIdsByUserAndLevel(
                userId = studentId,
                levelId = exam.level.id
            )

            val sampled = examAttemptSampler.sampleQuestions(
                exam = exam,
                rules = rules,
                pinnedQuestions = pinned,
                activePool = activePool,
                seenRootIds = seenRootIds,
                appFlavor = appFlavor
            )

            val chosenIds = sampled.map { it.questionId }.distinct()
            val chosenQuestionsById = questionBankRepository.findWithTopicByIdIn(chosenIds).associateBy { it.id }

            val rawSum = sampled.fold(BigDecimal.ZERO) { acc, item -> acc.add(item.basePointsSnapshot) }
            val createdAttempt = examAttemptRepository.saveAndFlush(
                ExamAttempt(
                    exam = exam,
                    user = userRepository.getReferenceById(studentId),
                    attemptStatus = ExamAttemptStatus.IN_PROGRESS,
                    appFlavor = appFlavor,
                    startedAt = now,
                    rawBasePointsSum = rawSum,
                    maxPossibleScore = exam.totalScore
                )
            )
            val questionEntities = sampled.map { item ->
                val bankQuestion = chosenQuestionsById[item.questionId] ?: throw BankQuestionNotFoundException()
                ExamAttemptQuestion(
                    attempt = createdAttempt,
                    question = bankQuestion,
                    questionOrder = item.questionOrder,
                    basePointsSnapshot = item.basePointsSnapshot,
                    scaledPoints = item.scaledPoints,
                    optionsSeed = item.optionsSeed,
                    isPinned = item.isPinned
                )
            }
            val savedQuestions = examAttemptQuestionRepository.saveAll(questionEntities)
            createdAttempt to savedQuestions
        }

        val questionDtos = examQuestionResponseMapper.mapFromAttemptQuestions(attemptQuestions)
        return TakeExamResponse(
            id = exam.id,
            attemptId = attempt.id,
            title = exam.title,
            description = exam.description,
            totalScore = exam.totalScore,
            startAt = exam.startAt,
            endAt = exam.endAt,
            questions = questionDtos
        )
    }

    private fun loadExistingAttemptForSolving(
        studentId: UUID,
        examId: Long,
        now: Instant
    ): TakeExamResponse {
        val (exam, _) = loadAndValidateActiveExamForStudent(studentId, examId, now)
        val existingAttempt = examAttemptRepository.findByExamIdAndUserIdAndArchivedAtIsNull(examId, studentId)
            ?: throw ExamAttemptNotFoundException()
        if (existingAttempt.attemptStatus == ExamAttemptStatus.SUBMITTED) {
            throw ExamAlreadySubmittedException()
        }
        val lockedQuestions = examAttemptQuestionRepository.findByAttemptIdOrderByQuestionOrderAsc(existingAttempt.id)
        val questionDtos = examQuestionResponseMapper.mapFromAttemptQuestions(lockedQuestions)
        return TakeExamResponse(
            id = exam.id,
            attemptId = existingAttempt.id,
            title = exam.title,
            description = exam.description,
            totalScore = exam.totalScore,
            startAt = exam.startAt,
            endAt = exam.endAt,
            questions = questionDtos
        )
    }

    fun uploadAnswerMedia(
        studentId: UUID,
        examId: Long,
        questionId: Long,
        file: MultipartFile
    ): ExamMediaUploadResponse {
        val uploadSpec = executeInTransaction {
            loadAndValidateActiveExamForStudent(studentId, examId, Instant.now())
            val attempt = examAttemptRepository.findByExamIdAndUserIdAndArchivedAtIsNull(examId, studentId)
                ?: throw ExamAttemptNotFoundException()
            if (attempt.attemptStatus == ExamAttemptStatus.SUBMITTED) {
                throw ExamAlreadySubmittedException()
            }

            val attemptQuestion = examAttemptQuestionRepository.findByAttemptIdAndQuestionId(attempt.id, questionId)
                ?: throw ExamValidationException("error.exam.question_not_in_attempt")

            val question = attemptQuestion.question
            when (question.questionType) {
                QuestionType.FILE_UPLOAD -> ExamMediaCategory.STUDENT_FILE to
                    ExamAllowedFileTypes.resolveAllowedExtensions(question.allowedFileTypes)
                QuestionType.AUDIO_RECORDING -> ExamMediaCategory.STUDENT_AUDIO to null
                else -> throw ExamValidationException("error.exam.upload_not_allowed_for_question_type")
            }
        }

        val (category, allowedExtensionsOverride) = uploadSpec
        val stored = examMediaStorageService.uploadExamMedia(
            file = file,
            category = category,
            folderName = "exams/$examId/submissions/$studentId",
            fileName = "q-${questionId}-${UUID.randomUUID()}",
            allowedExtensionsOverride = allowedExtensionsOverride
        )
        val publicUrl = examMediaStorageService.toPublicUrl(stored.relativePath) ?: stored.relativePath
        return ExamMediaUploadResponse(
            relativePath = stored.relativePath,
            publicUrl = publicUrl,
            fileName = stored.fileName,
            mimeType = stored.mimeType,
            sizeBytes = stored.sizeBytes
        )
    }

    private fun <T : Any> executeInTransaction(action: () -> T): T {
        lateinit var result: T
        transactionOperations.executeWithoutResult {
            result = action()
        }
        return result
    }

    @Transactional
    fun submitExam(
        studentId: UUID,
        examId: Long,
        request: SubmitExamRequest
    ): ExamSubmissionResponse {
        val now = Instant.now()
        val (exam, _) = loadAndValidateStartedExamForStudent(studentId, examId, now)

        val attempt = examAttemptRepository.findActiveByExamIdAndUserIdForUpdate(examId, studentId)
            ?: throw ExamAttemptNotFoundException()
        if (attempt.attemptStatus == ExamAttemptStatus.SUBMITTED) {
            throw ExamAlreadySubmittedException()
        }

        val effectiveSubmittedAt = resolveSubmissionTimestamp(
            request = request,
            attempt = attempt,
            exam = exam,
            now = now
        )

        val attemptQuestions = examAttemptQuestionRepository.findByAttemptIdOrderByQuestionOrderAsc(attempt.id)
        val requiredQuestionIds = attemptQuestions.map { it.question.id }.toSet()
        val answeredQuestionIds = request.answers.map { it.questionId }.toSet()

        val isForcedSubmit = request.submissionReason != ExamSubmissionReason.NORMAL
        if (request.answers.size != answeredQuestionIds.size) {
            throw ExamValidationException("error.exam.invalid_answer_format")
        }
        if (!requiredQuestionIds.containsAll(answeredQuestionIds)) {
            throw ExamValidationException("error.exam.question_not_in_attempt")
        }
        if (!isForcedSubmit && requiredQuestionIds != answeredQuestionIds) {
            throw ExamValidationException("error.exam.all_questions_required")
        }

        val questionIds = attemptQuestions.map { it.question.id }.distinct()
        val optionsByQuestionId = questionBankOptionRepository
            .findByQuestionIdInOrderByQuestionIdAscDisplayOrderAsc(questionIds)
            .groupBy { it.question.id }
        val acceptedByQuestionId = questionBankAcceptedAnswerRepository
            .findByQuestionIdInOrderByQuestionIdAscBlankIndexAscIdAsc(questionIds)
            .groupBy { it.question.id }

        val answersByQuestionId = request.answers.associateBy { it.questionId }
        val gradedPairs = attemptQuestions.map { aq ->
            val rawAnswerReq = answersByQuestionId[aq.question.id] ?: emptySubmitAnswerRequest(aq.question.id)
            val normalizedAnswerReq = rawAnswerReq.copy(
                fileUrl = examMediaStorageService.toRelativePath(rawAnswerReq.fileUrl)
            )
            val result = examAutoGrader.grade(
                examId = examId,
                studentId = studentId,
                attemptQuestion = aq,
                request = normalizedAnswerReq,
                options = optionsByQuestionId[aq.question.id].orEmpty(),
                acceptedAnswers = acceptedByQuestionId[aq.question.id].orEmpty(),
                forcedSubmit = isForcedSubmit
            )
            aq to result
        }

        val answerEntities = gradedPairs.map { (aq, graded) ->
            ExamAnswer(
                attempt = attempt,
                attemptQuestion = aq,
                question = aq.question,
                answerText = graded.answerText,
                selectedBoolean = graded.selectedBoolean,
                fileUrl = graded.fileUrl,
                fileName = graded.fileName,
                fileMimeType = graded.fileMimeType,
                fileSizeBytes = graded.fileSizeBytes,
                audioDurationSeconds = graded.audioDurationSeconds,
                gradingStatus = graded.gradingStatus,
                isCorrect = graded.isCorrect,
                earnedPoints = graded.earnedPoints
            )
        }
        val savedAnswers = examAnswerRepository.saveAll(answerEntities)

        val selectionEntities = mutableListOf<ExamAnswerSelection>()
        savedAnswers.forEachIndexed { index, savedAnswer ->
            val graded = gradedPairs[index].second
            graded.selections.forEach { sel ->
                selectionEntities.add(
                    ExamAnswerSelection(
                        answer = savedAnswer,
                        option = sel.option,
                        matchedOption = sel.matchedOption,
                        selectedOrder = sel.selectedOrder,
                        blankIndex = sel.blankIndex,
                        blankText = sel.blankText,
                        isItemCorrect = sel.isItemCorrect
                    )
                )
            }
        }
        if (selectionEntities.isNotEmpty()) {
            examAnswerSelectionRepository.saveAll(selectionEntities)
        }

        val autoGradedScore = savedAnswers
            .filter { it.gradingStatus == AnswerGradingStatus.AUTO_GRADED }
            .fold(BigDecimal.ZERO) { acc, ans -> acc.add(ans.earnedPoints ?: BigDecimal.ZERO) }
        val hasPendingManual = savedAnswers.any { it.gradingStatus == AnswerGradingStatus.PENDING_MANUAL_REVIEW }
        val gradingStatus = if (hasPendingManual) {
            SubmissionGradingStatus.PENDING_MANUAL_REVIEW
        } else {
            SubmissionGradingStatus.AUTO_GRADED
        }
        val totalScore = if (hasPendingManual) null else autoGradedScore

        val savedAttempt = examAttemptRepository.save(
            attempt.copy(
                attemptStatus = ExamAttemptStatus.SUBMITTED,
                submittedAt = effectiveSubmittedAt,
                gradingStatus = gradingStatus,
                autoGradedScore = autoGradedScore,
                manualGradedScore = null,
                totalScore = totalScore,
                submissionReason = request.submissionReason
            )
        )

        val savedLog = examGradingLogRepository.save(
            ExamGradingLog(
                attempt = savedAttempt,
                actionType = GradingActionType.AUTO_GRADED,
                actor = null,
                previousMaxScore = null,
                newMaxScore = savedAttempt.maxPossibleScore,
                previousTotalScore = null,
                newTotalScore = totalScore,
                createdAt = effectiveSubmittedAt
            )
        )
        val autoGradedItems = savedAnswers
            .filter { it.gradingStatus == AnswerGradingStatus.AUTO_GRADED }
            .map { answer ->
                ExamGradingLogItem(
                    log = savedLog,
                    answer = answer,
                    questionOrder = answer.attemptQuestion.questionOrder,
                    previousPoints = null,
                    newPoints = answer.earnedPoints,
                    previousFeedback = null,
                    newFeedback = answer.graderFeedback
                )
            }
        if (autoGradedItems.isNotEmpty()) {
            examGradingLogItemRepository.saveAll(autoGradedItems)
        }

        return ExamSubmissionResponse(
            attemptId = attempt.id,
            examId = exam.id,
            submittedAt = effectiveSubmittedAt
        )
    }

    private fun resolveSubmissionTimestamp(
        request: SubmitExamRequest,
        attempt: ExamAttempt,
        exam: Exam,
        now: Instant
    ): Instant {
        val clientSubmittedAt = request.submittedAt
        if (clientSubmittedAt == null) {
            if (now.isAfter(exam.endAt)) {
                if (request.submissionReason == ExamSubmissionReason.NORMAL) {
                    throw ExamEndedException()
                }
                return exam.endAt
            }
            return now
        }

        val minAllowed = attempt.startedAt.minusSeconds(SUBMISSION_CLOCK_SKEW_SECONDS)
        val maxAllowed = now.plusSeconds(SUBMISSION_CLOCK_SKEW_SECONDS)
        if (clientSubmittedAt.isBefore(minAllowed) || clientSubmittedAt.isAfter(maxAllowed)) {
            throw ExamValidationException("error.exam.invalid_submission_time")
        }

        return when {
            clientSubmittedAt.isBefore(attempt.startedAt) -> attempt.startedAt
            clientSubmittedAt.isAfter(exam.endAt) -> exam.endAt
            else -> clientSubmittedAt
        }
    }

    private fun emptySubmitAnswerRequest(questionId: Long): SubmitAnswerRequest {
        return SubmitAnswerRequest(
            questionId = questionId,
            answerText = null,
            selectedBoolean = null,
            selectedOptionIds = null,
            matchedPairs = null,
            orderedOptionIds = null,
            blankAnswers = null,
            fileUrl = null,
            fileName = null,
            fileMimeType = null,
            fileSizeBytes = null,
            audioDurationSeconds = null
        )
    }

    private fun loadAndValidateActiveExamForStudent(
        studentId: UUID,
        examId: Long,
        now: Instant
    ): Pair<Exam, User> {
        val (exam, user) = loadAndValidateStartedExamForStudent(studentId, examId, now)
        if (now.isAfter(exam.endAt)) {
            throw ExamEndedException()
        }

        return exam to user
    }

    private fun loadAndValidateStartedExamForStudent(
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

        return exam to user
    }

    private companion object {
        const val SUBMISSION_CLOCK_SKEW_SECONDS = 60L
    }

    private fun validateStudentEligibility(user: User, exam: Exam) {
        val isEnrolled = user.deaconsSchoolRecords.any { it.enrolled }
        val matchesLevel = user.deaconsSchoolLevel?.id == exam.level.id
        val matchesYear = exam.targetYears.any { it.id == user.deaconsSchoolYear?.id }

        if (!isEnrolled || !matchesLevel || !matchesYear) {
            throw ExamNotEligibleException()
        }

        val manuallyBlocked = examBlockedUserRepository.existsByExamIdAndUserId(exam.id, user.id)
        if (manuallyBlocked) {
            throw ExamBlockedException()
        }

        val minAttendancePercentage = exam.minAttendancePercentage
        if (minAttendancePercentage != null) {
            val requiredEventIds = examAttendanceEventRepository.findEventIdsByExamId(exam.id)
            if (requiredEventIds.isNotEmpty()) {
                val attendedEventIds = eventAttendeeRepository.findAttendedEventIdsByUserIdAndEventIdIn(
                    userId = user.id,
                    eventIds = requiredEventIds
                )
                val evaluation = examBlockEvaluator.evaluate(
                    manuallyBlocked = false,
                    minAttendancePercentage = minAttendancePercentage,
                    requiredEventIds = requiredEventIds,
                    attendedEventIds = attendedEventIds
                )
                if (evaluation.blocked) {
                    throw ExamBlockedException()
                }
            }
        }
    }
}
