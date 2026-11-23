package org.teEcclesia.exams.service

import org.springframework.data.domain.Page
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.Pageable
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.multipart.MultipartFile
import org.teEcclesia.exams.api.dto.request.SubmitExamRequest
import org.teEcclesia.exams.api.dto.response.ExamMediaUploadResponse
import org.teEcclesia.exams.api.dto.response.ExamSubmissionResponse
import org.teEcclesia.exams.api.dto.response.StudentExamSummaryResponse
import org.teEcclesia.exams.api.dto.response.TakeExamMatchingRightItemResponse
import org.teEcclesia.exams.api.dto.response.TakeExamOptionResponse
import org.teEcclesia.exams.api.dto.response.TakeExamQuestionResponse
import org.teEcclesia.exams.api.dto.response.TakeExamResponse
import org.teEcclesia.exams.engine.ExamAttemptSampler
import org.teEcclesia.exams.engine.ExamAutoGrader
import org.teEcclesia.exams.engine.TextNormalizer
import org.teEcclesia.exams.entity.Exam
import org.teEcclesia.exams.entity.ExamAnswer
import org.teEcclesia.exams.entity.ExamAnswerSelection
import org.teEcclesia.exams.entity.ExamAttempt
import org.teEcclesia.exams.entity.ExamAttemptQuestion
import org.teEcclesia.exams.entity.enums.AnswerGradingStatus
import org.teEcclesia.exams.entity.enums.AppFlavor
import org.teEcclesia.exams.entity.enums.ExamAttemptStatus
import org.teEcclesia.exams.entity.enums.QuestionType
import org.teEcclesia.exams.entity.enums.StudentExamStatus
import org.teEcclesia.exams.entity.enums.SubmissionGradingStatus
import org.teEcclesia.exams.exception.ExamAlreadySubmittedException
import org.teEcclesia.exams.exception.ExamAttemptNotFoundException
import org.teEcclesia.exams.exception.ExamEndedException
import org.teEcclesia.exams.exception.ExamNotEligibleException
import org.teEcclesia.exams.exception.ExamNotFoundException
import org.teEcclesia.exams.exception.ExamNotStartedException
import org.teEcclesia.exams.exception.ExamValidationException
import org.teEcclesia.exams.repository.ExamAnswerRepository
import org.teEcclesia.exams.repository.ExamAnswerSelectionRepository
import org.teEcclesia.exams.repository.ExamAttemptQuestionRepository
import org.teEcclesia.exams.repository.ExamAttemptRepository
import org.teEcclesia.exams.repository.ExamBlueprintRuleRepository
import org.teEcclesia.exams.repository.ExamPinnedQuestionRepository
import org.teEcclesia.exams.repository.ExamRepository
import org.teEcclesia.exams.repository.QuestionBankAcceptedAnswerRepository
import org.teEcclesia.exams.repository.QuestionBankOptionRepository
import org.teEcclesia.exams.repository.QuestionBankRepository
import org.teEcclesia.identity.entity.User
import org.teEcclesia.identity.exception.ResourceNotFoundException
import org.teEcclesia.identity.repository.UserRepository
import org.teEcclesia.storage.service.ExamMediaCategory
import org.teEcclesia.storage.service.ExamMediaStorageService
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID
import kotlin.random.Random

@Service
class StudentExamService(
    private val examRepository: ExamRepository,
    private val examBlueprintRuleRepository: ExamBlueprintRuleRepository,
    private val examPinnedQuestionRepository: ExamPinnedQuestionRepository,
    private val examAttemptRepository: ExamAttemptRepository,
    private val examAttemptQuestionRepository: ExamAttemptQuestionRepository,
    private val examAnswerRepository: ExamAnswerRepository,
    private val examAnswerSelectionRepository: ExamAnswerSelectionRepository,
    private val questionBankRepository: QuestionBankRepository,
    private val questionBankOptionRepository: QuestionBankOptionRepository,
    private val questionBankAcceptedAnswerRepository: QuestionBankAcceptedAnswerRepository,
    private val userRepository: UserRepository,
    private val examAttemptSampler: ExamAttemptSampler,
    private val examAutoGrader: ExamAutoGrader,
    private val textNormalizer: TextNormalizer,
    private val examMediaStorageService: ExamMediaStorageService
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

        val now = Instant.now()
        return examsPage.map { exam ->
            val status = when {
                submittedExamIds.contains(exam.id) -> StudentExamStatus.SUBMITTED
                now.isBefore(exam.startAt) -> StudentExamStatus.UPCOMING
                now.isAfter(exam.endAt) -> StudentExamStatus.MISSED
                else -> StudentExamStatus.ACTIVE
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
                questionCount = totalQuestions
            )
        }
    }

    @Transactional
    fun getExamDetailsForSolving(
        studentId: UUID,
        examId: Long,
        appFlavorHeader: String?
    ): TakeExamResponse {
        val now = Instant.now()
        val (exam, _) = loadAndValidateActiveExamForStudent(studentId, examId, now)
        val appFlavor = parseAppFlavor(appFlavorHeader)

        val existingAttempt = examAttemptRepository.findByExamIdAndUserId(examId, studentId)
        val (attempt, attemptQuestions) = if (existingAttempt != null) {
            if (existingAttempt.attemptStatus == ExamAttemptStatus.SUBMITTED) {
                throw ExamAlreadySubmittedException()
            }
            val lockedQuestions = examAttemptQuestionRepository.findByAttemptIdOrderByQuestionOrderAsc(existingAttempt.id)
            existingAttempt to lockedQuestions
        } else {
            val rules = examBlueprintRuleRepository.findByExamIdOrderByDisplayOrderAsc(examId)
            val pinned = examPinnedQuestionRepository.findByExamIdOrderByDisplayOrderAsc(examId)
            val activePool = questionBankRepository.findActiveWithTopicByLevelId(exam.level.id)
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

            val rawSum = sampled.fold(BigDecimal.ZERO) { acc, item -> acc.add(item.basePointsSnapshot) }
            val createdAttempt = examAttemptRepository.save(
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
                ExamAttemptQuestion(
                    attempt = createdAttempt,
                    question = item.question,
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

        val questionIds = attemptQuestions.map { it.question.id }.distinct()
        val optionsByQuestionId = if (questionIds.isEmpty()) {
            emptyMap()
        } else {
            questionBankOptionRepository.findByQuestionIdInOrderByQuestionIdAscDisplayOrderAsc(questionIds)
                .groupBy { it.question.id }
        }

        val questionDtos = attemptQuestions.map { aq ->
            val q = aq.question
            val qOptions = optionsByQuestionId[q.id].orEmpty()
            val seedRandom = Random(aq.optionsSeed)

            val options = when (q.questionType) {
                QuestionType.MULTIPLE_CHOICE_SINGLE,
                QuestionType.MULTIPLE_CHOICE_MULTI -> {
                    val ordered = if (q.shuffleOptions) qOptions.shuffled(seedRandom) else qOptions
                    ordered.map { opt ->
                        TakeExamOptionResponse(
                            id = opt.id,
                            optionText = opt.optionText,
                            imageUrl = examMediaStorageService.toPublicUrl(opt.imageUrl)
                        )
                    }
                }
                QuestionType.ORDERING -> {
                    qOptions.shuffled(seedRandom).map { opt ->
                        TakeExamOptionResponse(
                            id = opt.id,
                            optionText = opt.optionText,
                            imageUrl = examMediaStorageService.toPublicUrl(opt.imageUrl)
                        )
                    }
                }
                else -> emptyList()
            }

            val matchingLeft = if (q.questionType == QuestionType.MATCHING) {
                qOptions.map { opt ->
                    TakeExamOptionResponse(
                        id = opt.id,
                        optionText = opt.optionText,
                        imageUrl = examMediaStorageService.toPublicUrl(opt.imageUrl)
                    )
                }
            } else {
                emptyList()
            }

            val matchingRight = if (q.questionType == QuestionType.MATCHING) {
                qOptions.mapNotNull { opt ->
                    val key = opt.matchKey
                    val text = opt.matchText
                    if (key != null && text != null) {
                        TakeExamMatchingRightItemResponse(matchKey = key, text = text)
                    } else {
                        null
                    }
                }.shuffled(seedRandom)
            } else {
                emptyList()
            }

            val blankCount = if (q.questionType == QuestionType.FILL_IN_THE_BLANK) {
                textNormalizer.extractBlankIndices(q.questionText).size
            } else {
                0
            }

            TakeExamQuestionResponse(
                id = q.id,
                questionType = q.questionType,
                questionText = q.questionText,
                questionOrder = aq.questionOrder,
                scaledPoints = aq.scaledPoints,
                hint = q.hint,
                imageUrl = examMediaStorageService.toPublicUrl(q.imageUrl),
                options = options,
                matchingLeftItems = matchingLeft,
                matchingRightItems = matchingRight,
                blankCount = blankCount,
                allowedFileTypes = q.allowedFileTypes,
                maxAudioDurationSeconds = q.maxAudioDurationSeconds
            )
        }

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

    @Transactional(readOnly = true)
    fun uploadAnswerMedia(
        studentId: UUID,
        examId: Long,
        questionId: Long,
        file: MultipartFile
    ): ExamMediaUploadResponse {
        loadAndValidateActiveExamForStudent(studentId, examId, Instant.now())
        val attempt = examAttemptRepository.findByExamIdAndUserId(examId, studentId)
            ?: throw ExamAttemptNotFoundException()
        if (attempt.attemptStatus == ExamAttemptStatus.SUBMITTED) {
            throw ExamAlreadySubmittedException()
        }

        val attemptQuestion = examAttemptQuestionRepository.findByAttemptIdAndQuestionId(attempt.id, questionId)
            ?: throw ExamValidationException("error.exam.question_not_in_attempt")

        val category = when (attemptQuestion.question.questionType) {
            QuestionType.FILE_UPLOAD -> ExamMediaCategory.STUDENT_FILE
            QuestionType.AUDIO_RECORDING -> ExamMediaCategory.STUDENT_AUDIO
            else -> throw ExamValidationException("error.exam.upload_not_allowed_for_question_type")
        }

        val stored = examMediaStorageService.uploadExamMedia(
            file = file,
            category = category,
            folderName = "exams/$examId/submissions/$studentId",
            fileName = "q-${questionId}-${UUID.randomUUID()}"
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

    @Transactional
    fun submitExam(
        studentId: UUID,
        examId: Long,
        request: SubmitExamRequest
    ): ExamSubmissionResponse {
        val now = Instant.now()
        val (exam, _) = loadAndValidateActiveExamForStudent(studentId, examId, now)

        val attempt = examAttemptRepository.findByExamIdAndUserId(examId, studentId)
            ?: throw ExamAttemptNotFoundException()
        if (attempt.attemptStatus == ExamAttemptStatus.SUBMITTED) {
            throw ExamAlreadySubmittedException()
        }

        val attemptQuestions = examAttemptQuestionRepository.findByAttemptIdOrderByQuestionOrderAsc(attempt.id)
        val requiredQuestionIds = attemptQuestions.map { it.question.id }.toSet()
        val answeredQuestionIds = request.answers.map { it.questionId }.toSet()

        if (request.answers.size != requiredQuestionIds.size || requiredQuestionIds != answeredQuestionIds) {
            throw ExamValidationException("error.exam.all_questions_required")
        }

        val questionIds = attemptQuestions.map { it.question.id }.distinct()
        val optionsByQuestionId = questionBankOptionRepository
            .findByQuestionIdInOrderByQuestionIdAscDisplayOrderAsc(questionIds)
            .groupBy { it.question.id }
        val acceptedByQuestionId = questionBankAcceptedAnswerRepository
            .findByQuestionIdInOrderByQuestionIdAscBlankIndexAscIdAsc(questionIds)
            .groupBy { it.question.id }

        val attemptQuestionByQuestionId = attemptQuestions.associateBy { it.question.id }
        val gradedPairs = request.answers.map { answerReq ->
            val aq = attemptQuestionByQuestionId[answerReq.questionId]!!
            val normalizedAnswerReq = answerReq.copy(
                fileUrl = examMediaStorageService.toRelativePath(answerReq.fileUrl)
            )
            val result = examAutoGrader.grade(
                examId = examId,
                studentId = studentId,
                attemptQuestion = aq,
                request = normalizedAnswerReq,
                options = optionsByQuestionId[aq.question.id].orEmpty(),
                acceptedAnswers = acceptedByQuestionId[aq.question.id].orEmpty()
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

        examAttemptRepository.save(
            attempt.copy(
                attemptStatus = ExamAttemptStatus.SUBMITTED,
                submittedAt = now,
                gradingStatus = gradingStatus,
                autoGradedScore = autoGradedScore,
                manualGradedScore = null,
                totalScore = totalScore
            )
        )

        return ExamSubmissionResponse(
            attemptId = attempt.id,
            examId = exam.id,
            submittedAt = now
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

    private fun parseAppFlavor(headerValue: String?): AppFlavor {
        return when (headerValue?.trim()?.uppercase()) {
            "KIDS" -> AppFlavor.KIDS
            else -> AppFlavor.ADULTS
        }
    }
}
