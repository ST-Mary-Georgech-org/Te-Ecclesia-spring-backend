package org.teEcclesia.exams.service

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.multipart.MultipartFile
import org.teEcclesia.exams.api.dto.request.ConfirmImportQuestionItemRequest
import org.teEcclesia.exams.api.dto.request.ConfirmQuestionImportRequest
import org.teEcclesia.exams.api.dto.response.ConfirmQuestionImportResponse
import org.teEcclesia.exams.api.dto.response.NewLessonPreviewResponse
import org.teEcclesia.exams.api.dto.response.QuestionImportPreviewResponse
import org.teEcclesia.exams.engine.ExamAllowedFileTypes
import org.teEcclesia.exams.engine.TextNormalizer
import org.teEcclesia.exams.entity.QuestionBank
import org.teEcclesia.exams.entity.QuestionBankAcceptedAnswer
import org.teEcclesia.exams.entity.QuestionBankOption
import org.teEcclesia.exams.entity.QuestionTopic
import org.teEcclesia.exams.entity.QuestionTopicLesson
import org.teEcclesia.exams.entity.enums.QuestionType
import org.teEcclesia.exams.exception.ExamValidationException
import org.teEcclesia.exams.exception.QuestionTopicLessonNotFoundException
import org.teEcclesia.exams.exception.QuestionTopicNotFoundException
import org.teEcclesia.exams.repository.QuestionBankAcceptedAnswerRepository
import org.teEcclesia.exams.repository.QuestionBankOptionRepository
import org.teEcclesia.exams.repository.QuestionBankRepository
import org.teEcclesia.exams.repository.QuestionTopicLessonRepository
import org.teEcclesia.exams.repository.QuestionTopicRepository
import org.teEcclesia.identity.exception.ResourceNotFoundException
import org.teEcclesia.identity.repository.DeaconsSchoolLevelRepository
import org.teEcclesia.identity.repository.UserRepository
import org.teEcclesia.storage.service.ExamMediaStorageService
import java.math.BigDecimal
import java.time.Instant
import java.util.Locale
import java.util.UUID

@Service
class AdminQuestionImportService(
    private val levelRepository: DeaconsSchoolLevelRepository,
    private val userRepository: UserRepository,
    private val questionTopicRepository: QuestionTopicRepository,
    private val questionTopicLessonRepository: QuestionTopicLessonRepository,
    private val questionBankRepository: QuestionBankRepository,
    private val questionBankOptionRepository: QuestionBankOptionRepository,
    private val questionBankAcceptedAnswerRepository: QuestionBankAcceptedAnswerRepository,
    private val textNormalizer: TextNormalizer,
    private val examMediaStorageService: ExamMediaStorageService,
    private val questionTemplateGenerator: QuestionTemplateGenerator,
    private val questionExcelParser: QuestionExcelParser
) {

    @Transactional(readOnly = true)
    fun generateTemplate(levelId: Long): ByteArray {
        val level = levelRepository.findById(levelId)
            .orElseThrow { ResourceNotFoundException("error.deacons_level_not_found") }
        val topics = questionTopicRepository.findByLevelIdOrderByNameAsc(levelId)
        return questionTemplateGenerator.generate(level.id, level.name, topics)
    }

    @Transactional(readOnly = true)
    fun previewImport(levelId: Long, file: MultipartFile): QuestionImportPreviewResponse {
        ensureLevelExists(levelId)
        val topics = questionTopicRepository.findByLevelIdOrderByNameAsc(levelId)
        val lessons = if (topics.isEmpty()) {
            emptyList()
        } else {
            questionTopicLessonRepository.findByTopicIdInOrderByTopicIdAscLessonNumberAsc(topics.map { it.id })
        }

        val items = questionExcelParser.parse(file, topics, lessons)
        val validCount = items.count { it.valid }
        val newTopicsToCreate = items
            .asSequence()
            .filter { it.isNewTopic && !it.topicName.isNullOrBlank() }
            .map { it.topicName!!.trim() }
            .distinctBy { it.lowercase(Locale.ROOT) }
            .toList()

        val newLessonsToCreate = items
            .asSequence()
            .filter { it.isNewLesson && !it.topicName.isNullOrBlank() && it.lessonNumber != null }
            .distinctBy { it.topicName!!.trim().lowercase(Locale.ROOT) to it.lessonNumber!! }
            .map {
                NewLessonPreviewResponse(
                    topicName = it.topicName!!.trim(),
                    lessonNumber = it.lessonNumber!!,
                    lessonTitle = it.lessonTitle
                )
            }
            .toList()

        return QuestionImportPreviewResponse(
            totalRows = items.size,
            validCount = validCount,
            invalidCount = items.size - validCount,
            newTopicsToCreate = newTopicsToCreate,
            newLessonsToCreate = newLessonsToCreate,
            items = items
        )
    }

    @Transactional
    fun confirmImport(
        callerId: UUID,
        levelId: Long,
        request: ConfirmQuestionImportRequest
    ): ConfirmQuestionImportResponse {
        ensureLevelExists(levelId)
        if (request.items.size > MAX_IMPORT_ROWS) {
            throw ExamValidationException("error.exam.excel_too_many_rows")
        }

        request.items.forEach { item ->
            validateItem(item)
        }

        val existingTopics = questionTopicRepository.findByLevelIdOrderByNameAsc(levelId)
        val topicsById = existingTopics.associateBy { it.id }.toMutableMap()
        val topicsByName = existingTopics.associateBy { it.name.trim().lowercase(Locale.ROOT) }.toMutableMap()

        val existingLessons = if (existingTopics.isEmpty()) {
            emptyList()
        } else {
            questionTopicLessonRepository.findByTopicIdInOrderByTopicIdAscLessonNumberAsc(existingTopics.map { it.id })
        }
        val lessonsById = existingLessons.associateBy { it.id }.toMutableMap()
        val lessonsByTopicAndNumber = existingLessons.associateBy { it.topic.id to it.lessonNumber }.toMutableMap()

        val levelRef = levelRepository.getReferenceById(levelId)
        val now = Instant.now()

        val newTopicMap = linkedMapOf<String, QuestionTopic>()
        for (item in request.items) {
            if (item.topicId != null) {
                if (item.topicId !in topicsById) {
                    throw QuestionTopicNotFoundException()
                }
            } else if (!item.topicName.isNullOrBlank()) {
                val trimmed = item.topicName.trim()
                val key = trimmed.lowercase(Locale.ROOT)
                if (key !in topicsByName && key !in newTopicMap) {
                    newTopicMap[key] = QuestionTopic(
                        level = levelRef,
                        name = trimmed,
                        createdAt = now
                    )
                }
            }
        }

        val createdTopics = if (newTopicMap.isEmpty()) {
            emptyList()
        } else {
            questionTopicRepository.saveAll(newTopicMap.values)
        }
        createdTopics.forEach { topic ->
            topicsById[topic.id] = topic
            topicsByName[topic.name.trim().lowercase(Locale.ROOT)] = topic
        }

        val newLessonMap = linkedMapOf<Pair<Long, Int>, QuestionTopicLesson>()
        for (item in request.items) {
            val resolvedTopic = resolveTopic(item, topicsById, topicsByName)
            if (item.lessonId != null) {
                if (resolvedTopic == null) {
                    throw ExamValidationException("error.exam.lesson_requires_topic")
                }
                val existingLesson = lessonsById[item.lessonId]
                if (existingLesson == null || existingLesson.topic.id != resolvedTopic.id) {
                    throw QuestionTopicLessonNotFoundException()
                }
            } else if (item.lessonNumber != null) {
                if (resolvedTopic == null) {
                    throw ExamValidationException("error.exam.lesson_requires_topic")
                }
                val key = resolvedTopic.id to item.lessonNumber
                if (key !in lessonsByTopicAndNumber && key !in newLessonMap) {
                    newLessonMap[key] = QuestionTopicLesson(
                        topic = resolvedTopic,
                        lessonNumber = item.lessonNumber,
                        title = item.lessonTitle?.trim()?.ifEmpty { null },
                        createdAt = now
                    )
                }
            }
        }

        val createdLessons = if (newLessonMap.isEmpty()) {
            emptyList()
        } else {
            questionTopicLessonRepository.saveAll(newLessonMap.values)
        }
        createdLessons.forEach { lesson ->
            lessonsById[lesson.id] = lesson
            lessonsByTopicAndNumber[lesson.topic.id to lesson.lessonNumber] = lesson
        }

        val creatorRef = userRepository.getReferenceById(callerId)
        val questionEntities = request.items.map { item ->
            val topic = resolveTopic(item, topicsById, topicsByName)
            val lesson = resolveLesson(item, topic, lessonsById, lessonsByTopicAndNumber)
            val effectiveAutoGraded = resolveAutoGraded(item.questionType, item.isAutoGraded)
            val effectivePartialCredit = resolvePartialCredit(item.questionType, item.allowPartialCredit)

            QuestionBank(
                level = levelRef,
                topic = topic,
                lesson = lesson,
                questionType = item.questionType,
                difficulty = item.difficulty,
                questionText = item.questionText.trim(),
                basePoints = item.basePoints,
                hint = item.hint?.trim()?.ifEmpty { null },
                imageUrl = examMediaStorageService.toRelativePath(item.imageUrl),
                isAutoGraded = effectiveAutoGraded,
                shuffleOptions = item.questionType in SHUFFLEABLE_OPTION_TYPES && item.shuffleOptions,
                allowPartialCredit = effectivePartialCredit,
                correctBoolean = if (item.questionType == QuestionType.TRUE_FALSE) item.correctBoolean else null,
                caseSensitive = item.caseSensitive,
                normalizeArabic = item.normalizeArabic,
                normalizeCopticDiacritics = item.normalizeCopticDiacritics,
                allowedFileTypes = if (item.questionType == QuestionType.FILE_UPLOAD) {
                    ExamAllowedFileTypes.validateAndNormalize(item.allowedFileTypes)
                } else {
                    null
                },
                maxAudioDurationSeconds = if (item.questionType == QuestionType.AUDIO_RECORDING) {
                    item.maxAudioDurationSeconds ?: DEFAULT_AUDIO_DURATION_SECONDS
                } else {
                    null
                },
                isActive = true,
                version = 1,
                rootQuestionId = null,
                createdBy = creatorRef,
                createdAt = now,
                updatedAt = now
            )
        }

        val savedQuestions = questionBankRepository.saveAll(questionEntities)

        val optionEntities = mutableListOf<QuestionBankOption>()
        val acceptedAnswerEntities = mutableListOf<QuestionBankAcceptedAnswer>()

        savedQuestions.forEachIndexed { idx, savedQuestion ->
            val item = request.items[idx]
            if (item.questionType in OPTION_BASED_TYPES) {
                item.options.forEachIndexed { optIdx, opt ->
                    optionEntities.add(
                        QuestionBankOption(
                            question = savedQuestion,
                            optionText = opt.optionText.trim(),
                            imageUrl = examMediaStorageService.toRelativePath(opt.imageUrl),
                            matchText = if (item.questionType == QuestionType.MATCHING) opt.matchText?.trim() else null,
                            matchKey = if (item.questionType == QuestionType.MATCHING) UUID.randomUUID() else null,
                            displayOrder = if (opt.displayOrder > 0) opt.displayOrder else optIdx + 1,
                            correctOrder = if (item.questionType == QuestionType.ORDERING) (opt.correctOrder ?: (optIdx + 1)) else null,
                            isCorrect = if (item.questionType in CORRECT_FLAG_OPTION_TYPES) opt.isCorrect else false
                        )
                    )
                }
            }

            if (item.questionType in ACCEPTED_ANSWER_TYPES && savedQuestion.isAutoGraded) {
                item.acceptedAnswers
                    .asSequence()
                    .filter { it.acceptedText.isNotBlank() }
                    .mapNotNull { ans ->
                        val trimmed = ans.acceptedText.trim()
                        val normalized = textNormalizer.normalize(
                            raw = trimmed,
                            caseSensitive = item.caseSensitive,
                            normalizeArabic = item.normalizeArabic,
                            normalizeCopticDiacritics = item.normalizeCopticDiacritics
                        )
                        if (normalized.isBlank()) {
                            null
                        } else {
                            val blankIdx = if (item.questionType == QuestionType.SHORT_ANSWER) 0 else ans.blankIndex
                            QuestionBankAcceptedAnswer(
                                question = savedQuestion,
                                blankIndex = blankIdx,
                                acceptedText = trimmed,
                                normalizedText = normalized
                            )
                        }
                    }
                    .distinctBy { it.blankIndex to it.normalizedText }
                    .forEach { acceptedAnswerEntities.add(it) }
            }
        }

        if (optionEntities.isNotEmpty()) {
            questionBankOptionRepository.saveAll(optionEntities)
        }
        if (acceptedAnswerEntities.isNotEmpty()) {
            questionBankAcceptedAnswerRepository.saveAll(acceptedAnswerEntities)
        }

        return ConfirmQuestionImportResponse(
            importedCount = savedQuestions.size,
            createdTopicsCount = createdTopics.size,
            createdLessonsCount = createdLessons.size,
            questionIds = savedQuestions.map { it.id }
        )
    }

    private fun ensureLevelExists(levelId: Long) {
        if (!levelRepository.existsById(levelId)) {
            throw ResourceNotFoundException("error.deacons_level_not_found")
        }
    }

    private fun resolveTopic(
        item: ConfirmImportQuestionItemRequest,
        topicsById: Map<Long, QuestionTopic>,
        topicsByName: Map<String, QuestionTopic>
    ): QuestionTopic? {
        if (item.topicId != null) {
            return topicsById[item.topicId]
        }
        val trimmed = item.topicName?.trim()?.ifEmpty { null } ?: return null
        return topicsByName[trimmed.lowercase(Locale.ROOT)]
    }

    private fun resolveLesson(
        item: ConfirmImportQuestionItemRequest,
        topic: QuestionTopic?,
        lessonsById: Map<Long, QuestionTopicLesson>,
        lessonsByTopicAndNumber: Map<Pair<Long, Int>, QuestionTopicLesson>
    ): QuestionTopicLesson? {
        if (topic == null) {
            return null
        }
        if (item.lessonId != null) {
            return lessonsById[item.lessonId]
        }
        if (item.lessonNumber != null) {
            return lessonsByTopicAndNumber[topic.id to item.lessonNumber]
        }
        return null
    }

    private fun validateItem(item: ConfirmImportQuestionItemRequest) {
        if (item.lessonNumber != null && item.lessonNumber <= 0) {
            throw ExamValidationException("error.exam.excel_invalid_lesson_number")
        }
        if ((item.lessonId != null || item.lessonNumber != null) &&
            item.topicId == null &&
            item.topicName.isNullOrBlank()
        ) {
            throw ExamValidationException("error.exam.lesson_requires_topic")
        }
        if (item.questionText.isBlank()) {
            throw ExamValidationException("error.exam.invalid_question_text")
        }
        if (item.basePoints <= BigDecimal.ZERO) {
            throw ExamValidationException("error.exam.invalid_base_points")
        }

        val effectiveAutoGraded = resolveAutoGraded(item.questionType, item.isAutoGraded)
        when (item.questionType) {
            QuestionType.MULTIPLE_CHOICE_SINGLE -> {
                if (item.options.size < 2 || item.options.any { it.optionText.isBlank() }) {
                    throw ExamValidationException("error.exam.invalid_options")
                }
                if (item.options.count { it.isCorrect } != 1) {
                    throw ExamValidationException("error.exam.invalid_correct_option")
                }
            }
            QuestionType.MULTIPLE_CHOICE_MULTI -> {
                if (item.options.size < 2 || item.options.any { it.optionText.isBlank() }) {
                    throw ExamValidationException("error.exam.invalid_options")
                }
                if (item.options.none { it.isCorrect }) {
                    throw ExamValidationException("error.exam.invalid_correct_option")
                }
            }
            QuestionType.TRUE_FALSE -> {
                if (item.correctBoolean == null) {
                    throw ExamValidationException("error.exam.invalid_true_false_answer")
                }
            }
            QuestionType.MATCHING -> {
                if (item.options.size < 2 ||
                    item.options.any { it.optionText.isBlank() || it.matchText.isNullOrBlank() }
                ) {
                    throw ExamValidationException("error.exam.invalid_matching_pairs")
                }
            }
            QuestionType.ORDERING -> {
                if (item.options.size < 2 || item.options.any { it.optionText.isBlank() }) {
                    throw ExamValidationException("error.exam.invalid_ordering_items")
                }
                val orders = item.options.mapIndexed { idx, opt -> opt.correctOrder ?: (idx + 1) }.sorted()
                if (orders != (1..item.options.size).toList()) {
                    throw ExamValidationException("error.exam.invalid_ordering_items")
                }
            }
            QuestionType.SHORT_ANSWER -> {
                if (effectiveAutoGraded) {
                    val hasValidAnswer = item.acceptedAnswers.any { ans ->
                        ans.blankIndex == 0 &&
                            ans.acceptedText.isNotBlank() &&
                            textNormalizer.normalize(
                                raw = ans.acceptedText.trim(),
                                caseSensitive = item.caseSensitive,
                                normalizeArabic = item.normalizeArabic,
                                normalizeCopticDiacritics = item.normalizeCopticDiacritics
                            ).isNotBlank()
                    }
                    if (!hasValidAnswer) {
                        throw ExamValidationException("error.exam.invalid_accepted_answers")
                    }
                }
            }
            QuestionType.FILL_IN_THE_BLANK -> {
                val blankIndices = textNormalizer.extractBlankIndices(item.questionText)
                if (blankIndices.isEmpty() || blankIndices != (1..blankIndices.size).toList()) {
                    throw ExamValidationException("error.exam.invalid_fill_blanks")
                }
                val blankIndexSet = blankIndices.toSet()
                if (item.acceptedAnswers.any { it.acceptedText.isNotBlank() && it.blankIndex !in blankIndexSet }) {
                    throw ExamValidationException("error.exam.invalid_fill_blanks")
                }
                if (effectiveAutoGraded) {
                    val answersByBlank = item.acceptedAnswers
                        .filter { ans ->
                            ans.acceptedText.isNotBlank() &&
                                textNormalizer.normalize(
                                    raw = ans.acceptedText.trim(),
                                    caseSensitive = item.caseSensitive,
                                    normalizeArabic = item.normalizeArabic,
                                    normalizeCopticDiacritics = item.normalizeCopticDiacritics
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
                val duration = item.maxAudioDurationSeconds
                if (duration != null && (duration !in 10..300)) {
                    throw ExamValidationException("error.exam.invalid_audio_duration")
                }
            }
            QuestionType.FILE_UPLOAD -> {
                ExamAllowedFileTypes.validateAndNormalize(item.allowedFileTypes)
            }
            QuestionType.ESSAY -> Unit
        }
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

    private companion object {
        const val MAX_IMPORT_ROWS = 500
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
