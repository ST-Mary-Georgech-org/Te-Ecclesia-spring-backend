package org.teEcclesia.exams.service

import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.multipart.MultipartFile
import org.teEcclesia.exams.api.dto.request.CreateQuestionTopicRequest
import org.teEcclesia.exams.api.dto.request.CreateTopicLessonRequest
import org.teEcclesia.exams.api.dto.request.SaveBankQuestionAcceptedAnswerRequest
import org.teEcclesia.exams.api.dto.request.SaveBankQuestionOptionRequest
import org.teEcclesia.exams.api.dto.request.SaveBankQuestionRequest
import org.teEcclesia.exams.api.dto.request.UpdateQuestionTopicRequest
import org.teEcclesia.exams.api.dto.request.UpdateTopicLessonRequest
import org.teEcclesia.exams.api.dto.response.AdminBankAcceptedAnswerResponse
import org.teEcclesia.exams.api.dto.response.AdminBankQuestionDetailResponse
import org.teEcclesia.exams.api.dto.response.AdminBankQuestionOptionResponse
import org.teEcclesia.exams.api.dto.response.AdminBankQuestionSummaryResponse
import org.teEcclesia.exams.api.dto.response.BankInventoryItemResponse
import org.teEcclesia.exams.api.dto.response.ExamMediaUploadResponse
import org.teEcclesia.exams.api.dto.response.QuestionTopicLessonResponse
import org.teEcclesia.exams.api.dto.response.QuestionTopicResponse
import org.teEcclesia.exams.engine.ExamAllowedFileTypes
import org.teEcclesia.exams.engine.TextNormalizer
import org.teEcclesia.exams.entity.QuestionBank
import org.teEcclesia.exams.entity.QuestionBankAcceptedAnswer
import org.teEcclesia.exams.entity.QuestionBankOption
import org.teEcclesia.exams.entity.QuestionTopic
import org.teEcclesia.exams.entity.QuestionTopicLesson
import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType
import org.teEcclesia.exams.exception.BankQuestionNotFoundException
import org.teEcclesia.exams.exception.ExamValidationException
import org.teEcclesia.exams.exception.QuestionTopicAlreadyExistsException
import org.teEcclesia.exams.exception.QuestionTopicInUseException
import org.teEcclesia.exams.exception.QuestionTopicLessonAlreadyExistsException
import org.teEcclesia.exams.exception.QuestionTopicLessonInUseException
import org.teEcclesia.exams.exception.QuestionTopicLessonNotFoundException
import org.teEcclesia.exams.exception.QuestionTopicNotFoundException
import org.teEcclesia.exams.repository.ExamAttemptQuestionRepository
import org.teEcclesia.exams.repository.ExamBlueprintRuleRepository
import org.teEcclesia.exams.repository.ExamPinnedQuestionRepository
import org.teEcclesia.exams.repository.ExamRepository
import org.teEcclesia.exams.repository.QuestionBankAcceptedAnswerRepository
import org.teEcclesia.exams.repository.QuestionBankOptionRepository
import org.teEcclesia.exams.repository.QuestionBankRepository
import org.teEcclesia.exams.repository.QuestionTopicLessonRepository
import org.teEcclesia.exams.repository.QuestionTopicRepository
import org.teEcclesia.identity.exception.ResourceNotFoundException
import org.teEcclesia.identity.repository.DeaconsSchoolLevelRepository
import org.teEcclesia.identity.repository.UserRepository
import org.teEcclesia.storage.service.ExamMediaCategory
import org.teEcclesia.storage.service.ExamMediaStorageService
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

@Service
class AdminQuestionBankService(
    private val levelRepository: DeaconsSchoolLevelRepository,
    private val userRepository: UserRepository,
    private val questionTopicRepository: QuestionTopicRepository,
    private val questionTopicLessonRepository: QuestionTopicLessonRepository,
    private val questionBankRepository: QuestionBankRepository,
    private val questionBankOptionRepository: QuestionBankOptionRepository,
    private val questionBankAcceptedAnswerRepository: QuestionBankAcceptedAnswerRepository,
    private val examRepository: ExamRepository,
    private val examBlueprintRuleRepository: ExamBlueprintRuleRepository,
    private val examAttemptQuestionRepository: ExamAttemptQuestionRepository,
    private val examPinnedQuestionRepository: ExamPinnedQuestionRepository,
    private val textNormalizer: TextNormalizer,
    private val examMediaStorageService: ExamMediaStorageService
) {

    @Transactional(readOnly = true)
    fun getTopics(levelId: Long): List<QuestionTopicResponse> {
        ensureLevelExists(levelId)
        val topics = questionTopicRepository.findByLevelIdOrderByNameAsc(levelId)
        val topicIds = topics.map { it.id }
        val lessonsByTopicId = if (topicIds.isEmpty()) {
            emptyMap()
        } else {
            questionTopicLessonRepository.findByTopicIdInOrderByTopicIdAscLessonNumberAsc(topicIds)
                .groupBy { it.topic.id }
        }
        return topics.map { topic ->
            QuestionTopicResponse(
                id = topic.id,
                levelId = levelId,
                name = topic.name,
                lessons = lessonsByTopicId[topic.id].orEmpty().map { lesson ->
                    toLessonResponse(lesson)
                }
            )
        }
    }

    @Transactional
    fun createTopic(levelId: Long, request: CreateQuestionTopicRequest): QuestionTopicResponse {
        ensureLevelExists(levelId)
        val trimmedName = request.name.trim()
        if (questionTopicRepository.existsByLevelIdAndNameIgnoreCase(levelId, trimmedName)) {
            throw QuestionTopicAlreadyExistsException()
        }
        val saved = questionTopicRepository.save(
            QuestionTopic(
                level = levelRepository.getReferenceById(levelId),
                name = trimmedName
            )
        )
        return QuestionTopicResponse(
            id = saved.id,
            levelId = levelId,
            name = saved.name,
            lessons = emptyList()
        )
    }

    @Transactional
    fun updateTopic(levelId: Long, topicId: Long, request: UpdateQuestionTopicRequest): QuestionTopicResponse {
        val topic = questionTopicRepository.findByIdAndLevelId(topicId, levelId)
            ?: throw QuestionTopicNotFoundException()
        val trimmedName = request.name.trim()
        if (questionTopicRepository.existsByLevelIdAndNameIgnoreCaseAndIdNot(levelId, trimmedName, topicId)) {
            throw QuestionTopicAlreadyExistsException()
        }
        val saved = questionTopicRepository.save(topic.copy(name = trimmedName))
        val lessons = questionTopicLessonRepository.findByTopicIdOrderByLessonNumberAsc(topicId)
            .map { toLessonResponse(it) }
        return QuestionTopicResponse(
            id = saved.id,
            levelId = levelId,
            name = saved.name,
            lessons = lessons
        )
    }

    @Transactional
    fun deleteTopic(levelId: Long, topicId: Long) {
        val topic = questionTopicRepository.findByIdAndLevelId(topicId, levelId)
            ?: throw QuestionTopicNotFoundException()
        if (examBlueprintRuleRepository.existsByTopicId(topicId)) {
            throw QuestionTopicInUseException()
        }
        questionBankRepository.clearTopicReference(topicId)
        questionTopicLessonRepository.deleteByTopicId(topicId)
        examRepository.clearDefaultTopicReference(topicId)
        questionTopicRepository.delete(topic)
    }

    @Transactional
    fun createTopicLesson(
        levelId: Long,
        topicId: Long,
        request: CreateTopicLessonRequest
    ): QuestionTopicLessonResponse {
        val topic = questionTopicRepository.findByIdAndLevelId(topicId, levelId)
            ?: throw QuestionTopicNotFoundException()
        if (questionTopicLessonRepository.existsByTopicIdAndLessonNumber(topicId, request.lessonNumber)) {
            throw QuestionTopicLessonAlreadyExistsException()
        }
        val saved = questionTopicLessonRepository.save(
            QuestionTopicLesson(
                topic = topic,
                lessonNumber = request.lessonNumber,
                title = request.title?.trim()?.ifEmpty { null }
            )
        )
        return toLessonResponse(saved)
    }

    @Transactional
    fun updateTopicLesson(
        levelId: Long,
        topicId: Long,
        lessonId: Long,
        request: UpdateTopicLessonRequest
    ): QuestionTopicLessonResponse {
        questionTopicRepository.findByIdAndLevelId(topicId, levelId)
            ?: throw QuestionTopicNotFoundException()
        val lesson = questionTopicLessonRepository.findByIdAndTopicId(lessonId, topicId)
            ?: throw QuestionTopicLessonNotFoundException()
        if (questionTopicLessonRepository.existsByTopicIdAndLessonNumberAndIdNot(topicId, request.lessonNumber, lessonId)) {
            throw QuestionTopicLessonAlreadyExistsException()
        }
        val saved = questionTopicLessonRepository.save(
            lesson.copy(
                lessonNumber = request.lessonNumber,
                title = request.title?.trim()?.ifEmpty { null }
            )
        )
        return toLessonResponse(saved)
    }

    @Transactional
    fun deleteTopicLesson(levelId: Long, topicId: Long, lessonId: Long) {
        questionTopicRepository.findByIdAndLevelId(topicId, levelId)
            ?: throw QuestionTopicNotFoundException()
        val lesson = questionTopicLessonRepository.findByIdAndTopicId(lessonId, topicId)
            ?: throw QuestionTopicLessonNotFoundException()
        if (examBlueprintRuleRepository.existsByLessonId(lessonId)) {
            throw QuestionTopicLessonInUseException()
        }
        questionBankRepository.clearLessonReference(lessonId)
        questionTopicLessonRepository.delete(lesson)
    }

    @Transactional(readOnly = true)
    fun getBankQuestions(
        levelId: Long,
        topicId: Long?,
        lessonId: Long?,
        questionType: QuestionType?,
        difficulty: QuestionDifficulty?,
        search: String?,
        pageable: Pageable
    ): Page<AdminBankQuestionSummaryResponse> {
        ensureLevelExists(levelId)
        val searchPattern = search?.trim()?.takeIf { it.isNotEmpty() }?.lowercase()?.let { "%$it%" }
        return questionBankRepository.findBankPage(
            levelId = levelId,
            topicId = topicId,
            lessonId = lessonId,
            questionType = questionType,
            difficulty = difficulty,
            searchPattern = searchPattern,
            pageable = pageable
        ).map { question ->
            AdminBankQuestionSummaryResponse(
                id = question.id,
                levelId = levelId,
                topicId = question.topic?.id,
                topicName = question.topic?.name,
                lessonId = question.lesson?.id,
                lessonNumber = question.lesson?.lessonNumber,
                lessonTitle = question.lesson?.title,
                questionType = question.questionType,
                difficulty = question.difficulty,
                questionText = question.questionText,
                basePoints = question.basePoints,
                isAutoGraded = question.isAutoGraded,
                hasImage = !question.imageUrl.isNullOrBlank(),
                hasHint = !question.hint.isNullOrBlank(),
                version = question.version,
                createdAt = question.createdAt
            )
        }
    }

    @Transactional(readOnly = true)
    fun getBankInventory(levelId: Long): List<BankInventoryItemResponse> {
        ensureLevelExists(levelId)
        return questionBankRepository.getBankInventory(levelId).map { projection ->
            BankInventoryItemResponse(
                topicId = projection.getTopicId(),
                lessonId = projection.getLessonId(),
                questionType = projection.getQuestionType(),
                difficulty = projection.getDifficulty(),
                count = projection.getQuestionCount().toInt()
            )
        }
    }

    @Transactional(readOnly = true)
    fun getQuestionDetail(questionId: Long): AdminBankQuestionDetailResponse {
        val question = questionBankRepository.findWithTopicById(questionId)
            ?: throw BankQuestionNotFoundException()
        val options = questionBankOptionRepository.findByQuestionIdOrderByDisplayOrderAsc(questionId)
        val acceptedAnswers = questionBankAcceptedAnswerRepository.findByQuestionIdOrderByBlankIndexAscIdAsc(questionId)
        return toDetailResponse(question, options, acceptedAnswers)
    }

    @Transactional
    fun createQuestion(
        creatorId: UUID,
        levelId: Long,
        request: SaveBankQuestionRequest
    ): AdminBankQuestionDetailResponse {
        ensureLevelExists(levelId)
        val topic = resolveTopic(levelId, request.topicId)
        val lesson = resolveLesson(topic, request.lessonId)
        validateQuestionPayload(request)

        val now = Instant.now()
        val effectiveAutoGraded = resolveAutoGraded(request.questionType, request.isAutoGraded)
        val effectivePartialCredit = resolvePartialCredit(request.questionType, request.allowPartialCredit)
        val savedQuestion = questionBankRepository.save(
            QuestionBank(
                level = levelRepository.getReferenceById(levelId),
                topic = topic,
                lesson = lesson,
                questionType = request.questionType,
                difficulty = request.difficulty,
                questionText = request.questionText.trim(),
                basePoints = request.basePoints,
                hint = request.hint?.trim()?.ifEmpty { null },
                imageUrl = examMediaStorageService.toRelativePath(request.imageUrl),
                isAutoGraded = effectiveAutoGraded,
                shuffleOptions = request.questionType in SHUFFLEABLE_OPTION_TYPES && request.shuffleOptions,
                allowPartialCredit = effectivePartialCredit,
                correctBoolean = if (request.questionType == QuestionType.TRUE_FALSE) request.correctBoolean else null,
                caseSensitive = request.caseSensitive,
                normalizeArabic = request.normalizeArabic,
                normalizeCopticDiacritics = request.normalizeCopticDiacritics,
                allowedFileTypes = if (request.questionType == QuestionType.FILE_UPLOAD) {
                    ExamAllowedFileTypes.validateAndNormalize(request.allowedFileTypes)
                } else {
                    null
                },
                maxAudioDurationSeconds = if (request.questionType == QuestionType.AUDIO_RECORDING) {
                    request.maxAudioDurationSeconds ?: DEFAULT_AUDIO_DURATION_SECONDS
                } else {
                    null
                },
                isActive = true,
                version = 1,
                rootQuestionId = null,
                createdBy = userRepository.getReferenceById(creatorId),
                createdAt = now,
                updatedAt = now
            )
        )

        val savedOptions = saveOptions(savedQuestion, request.questionType, request.options)
        val savedAccepted = saveAcceptedAnswers(
            question = savedQuestion,
            questionType = request.questionType,
            isAutoGraded = effectiveAutoGraded,
            caseSensitive = request.caseSensitive,
            normalizeArabic = request.normalizeArabic,
            normalizeCopticDiacritics = request.normalizeCopticDiacritics,
            acceptedAnswers = request.acceptedAnswers
        )
        return toDetailResponse(savedQuestion, savedOptions, savedAccepted)
    }

    @Transactional
    fun updateQuestion(
        editorId: UUID,
        questionId: Long,
        request: SaveBankQuestionRequest
    ): AdminBankQuestionDetailResponse {
        val existing = questionBankRepository.findWithTopicById(questionId)
            ?: throw BankQuestionNotFoundException()
        if (!existing.isActive) {
            throw BankQuestionNotFoundException()
        }

        val levelId = existing.level.id
        val topic = resolveTopic(levelId, request.topicId)
        val lesson = resolveLesson(topic, request.lessonId)
        validateQuestionPayload(request)

        val now = Instant.now()
        val effectiveAutoGraded = resolveAutoGraded(request.questionType, request.isAutoGraded)
        val effectivePartialCredit = resolvePartialCredit(request.questionType, request.allowPartialCredit)
        val isUsed = examAttemptQuestionRepository.existsByQuestionId(questionId) ||
            examPinnedQuestionRepository.existsByQuestionId(questionId)

        val targetQuestion = if (!isUsed) {
            questionBankOptionRepository.deleteByQuestionId(questionId)
            questionBankAcceptedAnswerRepository.deleteByQuestionId(questionId)
            questionBankRepository.save(
                existing.copy(
                    topic = topic,
                    lesson = lesson,
                    questionType = request.questionType,
                    difficulty = request.difficulty,
                    questionText = request.questionText.trim(),
                    basePoints = request.basePoints,
                    hint = request.hint?.trim()?.ifEmpty { null },
                    imageUrl = examMediaStorageService.toRelativePath(request.imageUrl),
                    isAutoGraded = effectiveAutoGraded,
                    shuffleOptions = request.questionType in SHUFFLEABLE_OPTION_TYPES && request.shuffleOptions,
                    allowPartialCredit = effectivePartialCredit,
                    correctBoolean = if (request.questionType == QuestionType.TRUE_FALSE) request.correctBoolean else null,
                    caseSensitive = request.caseSensitive,
                    normalizeArabic = request.normalizeArabic,
                    normalizeCopticDiacritics = request.normalizeCopticDiacritics,
                    allowedFileTypes = if (request.questionType == QuestionType.FILE_UPLOAD) {
                        ExamAllowedFileTypes.validateAndNormalize(request.allowedFileTypes)
                    } else {
                        null
                    },
                    maxAudioDurationSeconds = if (request.questionType == QuestionType.AUDIO_RECORDING) {
                        request.maxAudioDurationSeconds ?: DEFAULT_AUDIO_DURATION_SECONDS
                    } else {
                        null
                    },
                    updatedAt = now
                )
            )
        } else {
            questionBankRepository.save(existing.copy(isActive = false, updatedAt = now))
            questionBankRepository.save(
                QuestionBank(
                    level = levelRepository.getReferenceById(levelId),
                    topic = topic,
                    lesson = lesson,
                    questionType = request.questionType,
                    difficulty = request.difficulty,
                    questionText = request.questionText.trim(),
                    basePoints = request.basePoints,
                    hint = request.hint?.trim()?.ifEmpty { null },
                    imageUrl = examMediaStorageService.toRelativePath(request.imageUrl),
                    isAutoGraded = effectiveAutoGraded,
                    shuffleOptions = request.questionType in SHUFFLEABLE_OPTION_TYPES && request.shuffleOptions,
                    allowPartialCredit = effectivePartialCredit,
                    correctBoolean = if (request.questionType == QuestionType.TRUE_FALSE) request.correctBoolean else null,
                    caseSensitive = request.caseSensitive,
                    normalizeArabic = request.normalizeArabic,
                    normalizeCopticDiacritics = request.normalizeCopticDiacritics,
                    allowedFileTypes = if (request.questionType == QuestionType.FILE_UPLOAD) {
                        ExamAllowedFileTypes.validateAndNormalize(request.allowedFileTypes)
                    } else {
                        null
                    },
                    maxAudioDurationSeconds = if (request.questionType == QuestionType.AUDIO_RECORDING) {
                        request.maxAudioDurationSeconds ?: DEFAULT_AUDIO_DURATION_SECONDS
                    } else {
                        null
                    },
                    isActive = true,
                    version = existing.version + 1,
                    rootQuestionId = existing.rootQuestionId ?: existing.id,
                    createdBy = userRepository.getReferenceById(editorId),
                    createdAt = now,
                    updatedAt = now
                )
            )
        }

        val savedOptions = saveOptions(targetQuestion, request.questionType, request.options)
        val savedAccepted = saveAcceptedAnswers(
            question = targetQuestion,
            questionType = request.questionType,
            isAutoGraded = effectiveAutoGraded,
            caseSensitive = request.caseSensitive,
            normalizeArabic = request.normalizeArabic,
            normalizeCopticDiacritics = request.normalizeCopticDiacritics,
            acceptedAnswers = request.acceptedAnswers
        )
        return toDetailResponse(targetQuestion, savedOptions, savedAccepted)
    }

    @Transactional
    fun deleteQuestion(questionId: Long) {
        val existing = questionBankRepository.findWithTopicById(questionId)
            ?: throw BankQuestionNotFoundException()
        if (!existing.isActive) {
            throw BankQuestionNotFoundException()
        }
        val isUsed = examAttemptQuestionRepository.existsByQuestionId(questionId) ||
            examPinnedQuestionRepository.existsByQuestionId(questionId)

        if (isUsed) {
            questionBankRepository.save(existing.copy(isActive = false, updatedAt = Instant.now()))
        } else {
            questionBankOptionRepository.deleteByQuestionId(questionId)
            questionBankAcceptedAnswerRepository.deleteByQuestionId(questionId)
            questionBankRepository.delete(existing)
        }
    }

    fun uploadQuestionMedia(file: MultipartFile): ExamMediaUploadResponse {
        val stored = examMediaStorageService.uploadExamMedia(
            file = file,
            category = ExamMediaCategory.QUESTION_IMAGE,
            folderName = "exams/media",
            fileName = UUID.randomUUID().toString()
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

    private fun ensureLevelExists(levelId: Long) {
        if (!levelRepository.existsById(levelId)) {
            throw ResourceNotFoundException("error.deacons_level_not_found")
        }
    }

    private fun resolveTopic(levelId: Long, topicId: Long?): QuestionTopic? {
        if (topicId == null) return null
        return questionTopicRepository.findByIdAndLevelId(topicId, levelId)
            ?: throw QuestionTopicNotFoundException()
    }

    private fun resolveLesson(topic: QuestionTopic?, lessonId: Long?): QuestionTopicLesson? {
        if (lessonId == null) return null
        if (topic == null) {
            throw ExamValidationException("error.exam.lesson_requires_topic")
        }
        return questionTopicLessonRepository.findByIdAndTopicId(lessonId, topic.id)
            ?: throw QuestionTopicLessonNotFoundException()
    }

    private fun toLessonResponse(lesson: QuestionTopicLesson): QuestionTopicLessonResponse {
        return QuestionTopicLessonResponse(
            id = lesson.id,
            topicId = lesson.topic.id,
            lessonNumber = lesson.lessonNumber,
            title = lesson.title
        )
    }

    private fun validateQuestionPayload(request: SaveBankQuestionRequest) {
        if (request.questionText.isBlank()) {
            throw ExamValidationException("error.exam.invalid_question_text")
        }
        if (request.basePoints <= BigDecimal.ZERO) {
            throw ExamValidationException("error.exam.invalid_base_points")
        }

        when (request.questionType) {
            QuestionType.MULTIPLE_CHOICE_SINGLE -> {
                if (request.options.size < 2 || request.options.any { it.optionText.isBlank() }) {
                    throw ExamValidationException("error.exam.invalid_options")
                }
                if (request.options.count { it.isCorrect } != 1) {
                    throw ExamValidationException("error.exam.invalid_correct_option")
                }
            }
            QuestionType.MULTIPLE_CHOICE_MULTI -> {
                if (request.options.size < 2 || request.options.any { it.optionText.isBlank() }) {
                    throw ExamValidationException("error.exam.invalid_options")
                }
                if (request.options.none { it.isCorrect }) {
                    throw ExamValidationException("error.exam.invalid_correct_option")
                }
            }
            QuestionType.TRUE_FALSE -> {
                if (request.correctBoolean == null) {
                    throw ExamValidationException("error.exam.invalid_true_false_answer")
                }
            }
            QuestionType.MATCHING -> {
                if (request.options.size < 2 ||
                    request.options.any { it.optionText.isBlank() || it.matchText.isNullOrBlank() }
                ) {
                    throw ExamValidationException("error.exam.invalid_matching_pairs")
                }
            }
            QuestionType.ORDERING -> {
                if (request.options.size < 2 || request.options.any { it.optionText.isBlank() }) {
                    throw ExamValidationException("error.exam.invalid_ordering_items")
                }
                val orders = request.options.mapIndexed { idx, opt -> opt.correctOrder ?: (idx + 1) }.sorted()
                if (orders != (1..request.options.size).toList()) {
                    throw ExamValidationException("error.exam.invalid_ordering_items")
                }
            }
            QuestionType.SHORT_ANSWER -> {
                if (request.isAutoGraded) {
                    val hasValidAnswer = request.acceptedAnswers.any { ans ->
                        ans.blankIndex == 0 &&
                            ans.acceptedText.isNotBlank() &&
                            textNormalizer.normalize(
                                raw = ans.acceptedText.trim(),
                                caseSensitive = request.caseSensitive,
                                normalizeArabic = request.normalizeArabic,
                                normalizeCopticDiacritics = request.normalizeCopticDiacritics
                            ).isNotBlank()
                    }
                    if (!hasValidAnswer) {
                        throw ExamValidationException("error.exam.invalid_accepted_answers")
                    }
                }
            }
            QuestionType.FILL_IN_THE_BLANK -> {
                val blankIndices = textNormalizer.extractBlankIndices(request.questionText)
                if (blankIndices.isEmpty() || blankIndices != (1..blankIndices.size).toList()) {
                    throw ExamValidationException("error.exam.invalid_fill_blanks")
                }
                val blankIndexSet = blankIndices.toSet()
                if (request.acceptedAnswers.any { it.acceptedText.isNotBlank() && it.blankIndex !in blankIndexSet }) {
                    throw ExamValidationException("error.exam.invalid_fill_blanks")
                }
                if (request.isAutoGraded) {
                    val answersByBlank = request.acceptedAnswers
                        .filter { ans ->
                            ans.acceptedText.isNotBlank() &&
                                textNormalizer.normalize(
                                    raw = ans.acceptedText.trim(),
                                    caseSensitive = request.caseSensitive,
                                    normalizeArabic = request.normalizeArabic,
                                    normalizeCopticDiacritics = request.normalizeCopticDiacritics
                                ).isNotBlank()
                        }
                        .groupBy { it.blankIndex }
                    val allCovered = blankIndices.all { !answersByBlank[it].isNullOrEmpty() }
                    if (!allCovered) {
                        throw ExamValidationException("error.exam.invalid_accepted_answers")
                    }
                }
            }
            QuestionType.AUDIO_RECORDING -> {
                val duration = request.maxAudioDurationSeconds
                if (duration != null && (duration !in 10..300)) {
                    throw ExamValidationException("error.exam.invalid_audio_duration")
                }
            }
            QuestionType.FILE_UPLOAD -> {
                ExamAllowedFileTypes.validateAndNormalize(request.allowedFileTypes)
            }
            QuestionType.ESSAY -> Unit
        }
    }

    private fun saveOptions(
        question: QuestionBank,
        questionType: QuestionType,
        options: List<SaveBankQuestionOptionRequest>
    ): List<QuestionBankOption> {
        if (questionType !in OPTION_BASED_TYPES) return emptyList()
        val entities = options.mapIndexed { index, opt ->
            QuestionBankOption(
                question = question,
                optionText = opt.optionText.trim(),
                imageUrl = examMediaStorageService.toRelativePath(opt.imageUrl),
                matchText = if (questionType == QuestionType.MATCHING) opt.matchText?.trim() else null,
                matchKey = if (questionType == QuestionType.MATCHING) UUID.randomUUID() else null,
                displayOrder = if (opt.displayOrder > 0) opt.displayOrder else index + 1,
                correctOrder = if (questionType == QuestionType.ORDERING) (opt.correctOrder ?: (index + 1)) else null,
                isCorrect = if (questionType in CORRECT_FLAG_OPTION_TYPES) opt.isCorrect else false
            )
        }
        return questionBankOptionRepository.saveAll(entities)
    }

    private fun saveAcceptedAnswers(
        question: QuestionBank,
        questionType: QuestionType,
        isAutoGraded: Boolean,
        caseSensitive: Boolean,
        normalizeArabic: Boolean,
        normalizeCopticDiacritics: Boolean,
        acceptedAnswers: List<SaveBankQuestionAcceptedAnswerRequest>
    ): List<QuestionBankAcceptedAnswer> {
        if (questionType !in ACCEPTED_ANSWER_TYPES || !isAutoGraded) {
            return emptyList()
        }
        val entities = acceptedAnswers
            .asSequence()
            .filter { it.acceptedText.isNotBlank() }
            .mapNotNull { ans ->
                val trimmed = ans.acceptedText.trim()
                val normalized = textNormalizer.normalize(
                    raw = trimmed,
                    caseSensitive = caseSensitive,
                    normalizeArabic = normalizeArabic,
                    normalizeCopticDiacritics = normalizeCopticDiacritics
                )
                if (normalized.isBlank()) {
                    null
                } else {
                    val blankIdx = if (questionType == QuestionType.SHORT_ANSWER) 0 else ans.blankIndex
                    QuestionBankAcceptedAnswer(
                        question = question,
                        blankIndex = blankIdx,
                        acceptedText = trimmed,
                        normalizedText = normalized
                    )
                }
            }
            .distinctBy { it.blankIndex to it.normalizedText }
            .toList()
        if (entities.isEmpty()) {
            return emptyList()
        }
        return questionBankAcceptedAnswerRepository.saveAll(entities)
    }

    private fun resolveAutoGraded(questionType: QuestionType, requested: Boolean): Boolean {
        return when (questionType) {
            QuestionType.MULTIPLE_CHOICE_SINGLE,
            QuestionType.MULTIPLE_CHOICE_MULTI,
            QuestionType.TRUE_FALSE,
            QuestionType.MATCHING,
            QuestionType.ORDERING -> true
            QuestionType.SHORT_ANSWER,
            QuestionType.FILL_IN_THE_BLANK -> requested
            QuestionType.ESSAY,
            QuestionType.FILE_UPLOAD,
            QuestionType.AUDIO_RECORDING -> false
        }
    }

    private fun resolvePartialCredit(questionType: QuestionType, requested: Boolean): Boolean {
        return when (questionType) {
            QuestionType.MULTIPLE_CHOICE_MULTI,
            QuestionType.MATCHING,
            QuestionType.ORDERING,
            QuestionType.FILL_IN_THE_BLANK -> requested
            else -> false
        }
    }

    private fun toDetailResponse(
        question: QuestionBank,
        options: List<QuestionBankOption>,
        acceptedAnswers: List<QuestionBankAcceptedAnswer>
    ): AdminBankQuestionDetailResponse {
        return AdminBankQuestionDetailResponse(
            id = question.id,
            levelId = question.level.id,
            topicId = question.topic?.id,
            topicName = question.topic?.name,
            lessonId = question.lesson?.id,
            lessonNumber = question.lesson?.lessonNumber,
            lessonTitle = question.lesson?.title,
            questionType = question.questionType,
            difficulty = question.difficulty,
            questionText = question.questionText,
            basePoints = question.basePoints,
            hint = question.hint,
            imagePath = question.imageUrl,
            imageUrl = examMediaStorageService.toPublicUrl(question.imageUrl),
            isAutoGraded = question.isAutoGraded,
            shuffleOptions = question.shuffleOptions,
            allowPartialCredit = question.allowPartialCredit,
            correctBoolean = question.correctBoolean,
            caseSensitive = question.caseSensitive,
            normalizeArabic = question.normalizeArabic,
            normalizeCopticDiacritics = question.normalizeCopticDiacritics,
            allowedFileTypes = question.allowedFileTypes,
            maxAudioDurationSeconds = question.maxAudioDurationSeconds,
            version = question.version,
            options = options.map { opt ->
                AdminBankQuestionOptionResponse(
                    id = opt.id,
                    optionText = opt.optionText,
                    imageUrl = examMediaStorageService.toPublicUrl(opt.imageUrl),
                    matchText = opt.matchText,
                    displayOrder = opt.displayOrder,
                    correctOrder = opt.correctOrder,
                    isCorrect = opt.isCorrect
                )
            },
            acceptedAnswers = acceptedAnswers.map { ans ->
                AdminBankAcceptedAnswerResponse(
                    id = ans.id,
                    blankIndex = ans.blankIndex,
                    acceptedText = ans.acceptedText
                )
            }
        )
    }

    private companion object {
        const val DEFAULT_AUDIO_DURATION_SECONDS = 120
        val OPTION_BASED_TYPES = setOf(
            QuestionType.MULTIPLE_CHOICE_SINGLE,
            QuestionType.MULTIPLE_CHOICE_MULTI,
            QuestionType.MATCHING,
            QuestionType.ORDERING
        )
        val SHUFFLEABLE_OPTION_TYPES = setOf(
            QuestionType.MULTIPLE_CHOICE_SINGLE,
            QuestionType.MULTIPLE_CHOICE_MULTI
        )
        val CORRECT_FLAG_OPTION_TYPES = setOf(
            QuestionType.MULTIPLE_CHOICE_SINGLE,
            QuestionType.MULTIPLE_CHOICE_MULTI
        )
        val ACCEPTED_ANSWER_TYPES = setOf(
            QuestionType.SHORT_ANSWER,
            QuestionType.FILL_IN_THE_BLANK
        )
    }
}
