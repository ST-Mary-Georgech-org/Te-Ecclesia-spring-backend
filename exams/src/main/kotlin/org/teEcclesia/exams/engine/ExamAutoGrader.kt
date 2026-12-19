package org.teEcclesia.exams.engine

import org.springframework.stereotype.Component
import org.teEcclesia.exams.api.dto.request.SubmitAnswerRequest
import org.teEcclesia.exams.entity.ExamAttemptQuestion
import org.teEcclesia.exams.entity.QuestionBank
import org.teEcclesia.exams.entity.QuestionBankAcceptedAnswer
import org.teEcclesia.exams.entity.QuestionBankOption
import org.teEcclesia.exams.entity.enums.AnswerGradingStatus
import org.teEcclesia.exams.entity.enums.QuestionType
import org.teEcclesia.exams.exception.ExamValidationException
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import java.util.UUID

@Component
class ExamAutoGrader(
    private val textNormalizer: TextNormalizer
) {

    fun grade(
        examId: Long,
        studentId: UUID,
        attemptQuestion: ExamAttemptQuestion,
        request: SubmitAnswerRequest,
        options: List<QuestionBankOption>,
        acceptedAnswers: List<QuestionBankAcceptedAnswer>,
        forcedSubmit: Boolean = false
    ): GradedAnswerResult {
        val question = attemptQuestion.question
        val maxPoints = attemptQuestion.scaledPoints

        return when (question.questionType) {
            QuestionType.ESSAY -> gradeEssay(request, forcedSubmit)
            QuestionType.SHORT_ANSWER -> gradeShortAnswer(question, request, acceptedAnswers, maxPoints, forcedSubmit)
            QuestionType.TRUE_FALSE -> gradeTrueFalse(question.correctBoolean, request, maxPoints, forcedSubmit)
            QuestionType.MULTIPLE_CHOICE_SINGLE -> gradeMcqSingle(request, options, maxPoints, forcedSubmit)
            QuestionType.MULTIPLE_CHOICE_MULTI -> gradeMcqMulti(question.allowPartialCredit, request, options, maxPoints, forcedSubmit)
            QuestionType.MATCHING -> gradeMatching(question.allowPartialCredit, request, options, maxPoints, forcedSubmit)
            QuestionType.ORDERING -> gradeOrdering(question.allowPartialCredit, request, options, maxPoints, forcedSubmit)
            QuestionType.FILL_IN_THE_BLANK -> gradeFillInTheBlank(question, request, acceptedAnswers, maxPoints, forcedSubmit)
            QuestionType.FILE_UPLOAD -> gradeMedia(examId, studentId, question, request, isAudio = false, forcedSubmit = forcedSubmit)
            QuestionType.AUDIO_RECORDING -> gradeMedia(examId, studentId, question, request, isAudio = true, forcedSubmit = forcedSubmit)
        }
    }

    private fun gradeEssay(request: SubmitAnswerRequest, forcedSubmit: Boolean): GradedAnswerResult {
        val text = request.answerText?.trim()?.takeIf { it.isNotEmpty() }
            ?: if (forcedSubmit) {
                return emptyManualForcedResult()
            } else {
                throw ExamValidationException("error.exam.empty_answer_not_allowed")
            }
        return GradedAnswerResult(
            answerText = text,
            selectedBoolean = null,
            fileUrl = null,
            fileName = null,
            fileMimeType = null,
            fileSizeBytes = null,
            audioDurationSeconds = null,
            gradingStatus = AnswerGradingStatus.PENDING_MANUAL_REVIEW,
            isCorrect = null,
            earnedPoints = null,
            selections = emptyList()
        )
    }

    private fun gradeShortAnswer(
        question: QuestionBank,
        request: SubmitAnswerRequest,
        acceptedAnswers: List<QuestionBankAcceptedAnswer>,
        maxPoints: BigDecimal,
        forcedSubmit: Boolean
    ): GradedAnswerResult {
        val text = request.answerText?.trim()?.takeIf { it.isNotEmpty() }
            ?: if (forcedSubmit) {
                return if (question.isAutoGraded) emptyForcedResult() else emptyManualForcedResult()
            } else {
                throw ExamValidationException("error.exam.empty_answer_not_allowed")
            }

        if (!question.isAutoGraded) {
            return GradedAnswerResult(
                answerText = text,
                selectedBoolean = null,
                fileUrl = null,
                fileName = null,
                fileMimeType = null,
                fileSizeBytes = null,
                audioDurationSeconds = null,
                gradingStatus = AnswerGradingStatus.PENDING_MANUAL_REVIEW,
                isCorrect = null,
                earnedPoints = null,
                selections = emptyList()
            )
        }

        val normalizedStudent = textNormalizer.normalize(
            raw = text,
            caseSensitive = question.caseSensitive,
            normalizeArabic = question.normalizeArabic,
            normalizeCopticDiacritics = question.normalizeCopticDiacritics
        )
        val acceptedSet = acceptedAnswers.map { it.normalizedText }.toSet()
        val isCorrect = normalizedStudent in acceptedSet
        val earned = if (isCorrect) maxPoints else BigDecimal.ZERO

        return GradedAnswerResult(
            answerText = text,
            selectedBoolean = null,
            fileUrl = null,
            fileName = null,
            fileMimeType = null,
            fileSizeBytes = null,
            audioDurationSeconds = null,
            gradingStatus = AnswerGradingStatus.AUTO_GRADED,
            isCorrect = isCorrect,
            earnedPoints = earned,
            selections = emptyList()
        )
    }

    private fun gradeTrueFalse(
        correctBoolean: Boolean?,
        request: SubmitAnswerRequest,
        maxPoints: BigDecimal,
        forcedSubmit: Boolean
    ): GradedAnswerResult {
        val selected = request.selectedBoolean
            ?: if (forcedSubmit) {
                return emptyForcedResult()
            } else {
                throw ExamValidationException("error.exam.invalid_answer_format")
            }
        val isCorrect = correctBoolean != null && selected == correctBoolean
        return GradedAnswerResult(
            answerText = null,
            selectedBoolean = selected,
            fileUrl = null,
            fileName = null,
            fileMimeType = null,
            fileSizeBytes = null,
            audioDurationSeconds = null,
            gradingStatus = AnswerGradingStatus.AUTO_GRADED,
            isCorrect = isCorrect,
            earnedPoints = if (isCorrect) maxPoints else BigDecimal.ZERO,
            selections = emptyList()
        )
    }

    private fun gradeMcqSingle(
        request: SubmitAnswerRequest,
        options: List<QuestionBankOption>,
        maxPoints: BigDecimal,
        forcedSubmit: Boolean
    ): GradedAnswerResult {
        val selectedIds = request.selectedOptionIds.orEmpty()
        if (selectedIds.isEmpty() && forcedSubmit) {
            return emptyForcedResult()
        }
        if (selectedIds.size != 1) {
            throw ExamValidationException("error.exam.invalid_answer_format")
        }
        val optionMap = options.associateBy { it.id }
        val chosenOption = optionMap[selectedIds[0]]
            ?: throw ExamValidationException("error.exam.invalid_answer_format")

        val isCorrect = chosenOption.isCorrect
        return GradedAnswerResult(
            answerText = null,
            selectedBoolean = null,
            fileUrl = null,
            fileName = null,
            fileMimeType = null,
            fileSizeBytes = null,
            audioDurationSeconds = null,
            gradingStatus = AnswerGradingStatus.AUTO_GRADED,
            isCorrect = isCorrect,
            earnedPoints = if (isCorrect) maxPoints else BigDecimal.ZERO,
            selections = listOf(
                GradedSelectionItem(
                    option = chosenOption,
                    matchedOption = null,
                    selectedOrder = null,
                    blankIndex = null,
                    blankText = null,
                    isItemCorrect = isCorrect
                )
            )
        )
    }

    private fun gradeMcqMulti(
        allowPartialCredit: Boolean,
        request: SubmitAnswerRequest,
        options: List<QuestionBankOption>,
        maxPoints: BigDecimal,
        forcedSubmit: Boolean
    ): GradedAnswerResult {
        val selectedIds = request.selectedOptionIds.orEmpty()
        if (selectedIds.isEmpty()) {
            if (forcedSubmit) {
                return emptyForcedResult()
            }
            throw ExamValidationException("error.exam.invalid_answer_format")
        }
        val selectedSet = selectedIds.toSet()
        if (selectedSet.size != selectedIds.size) {
            throw ExamValidationException("error.exam.invalid_answer_format")
        }

        val optionMap = options.associateBy { it.id }
        val chosenOptions = selectedIds.map { id ->
            optionMap[id] ?: throw ExamValidationException("error.exam.invalid_answer_format")
        }
        val correctIds = options.filter { it.isCorrect }.map { it.id }.toSet()

        val exactMatch = selectedSet == correctIds
        val earned = when {
            exactMatch -> maxPoints
            !allowPartialCredit || correctIds.isEmpty() -> BigDecimal.ZERO
            else -> {
                val correctPicked = selectedSet.count { it in correctIds }
                val wrongPicked = selectedSet.count { it !in correctIds }
                val netCorrect = (correctPicked - wrongPicked).coerceAtLeast(0)
                if (netCorrect == 0) {
                    BigDecimal.ZERO
                } else {
                    maxPoints.multiply(BigDecimal(netCorrect))
                        .divide(BigDecimal(correctIds.size), 2, RoundingMode.HALF_UP)
                }
            }
        }

        val selections = chosenOptions.map { option ->
            GradedSelectionItem(
                option = option,
                matchedOption = null,
                selectedOrder = null,
                blankIndex = null,
                blankText = null,
                isItemCorrect = option.isCorrect
            )
        }

        return GradedAnswerResult(
            answerText = null,
            selectedBoolean = null,
            fileUrl = null,
            fileName = null,
            fileMimeType = null,
            fileSizeBytes = null,
            audioDurationSeconds = null,
            gradingStatus = AnswerGradingStatus.AUTO_GRADED,
            isCorrect = exactMatch,
            earnedPoints = earned,
            selections = selections
        )
    }

    private fun gradeMatching(
        allowPartialCredit: Boolean,
        request: SubmitAnswerRequest,
        options: List<QuestionBankOption>,
        maxPoints: BigDecimal,
        forcedSubmit: Boolean
    ): GradedAnswerResult {
        if (options.isEmpty()) {
            throw ExamValidationException("error.exam.invalid_answer_format")
        }
        val pairs = request.matchedPairs.orEmpty()
        if (pairs.size != options.size) {
            if (forcedSubmit) {
                return emptyForcedResult()
            }
            throw ExamValidationException("error.exam.invalid_answer_format")
        }
        val optionById = options.associateBy { it.id }
        val optionByMatchKey = options.mapNotNull { opt -> opt.matchKey?.let { it to opt } }.toMap()

        val leftIds = pairs.map { it.leftOptionId }.toSet()
        val rightKeys = pairs.map { it.rightMatchKey }.toSet()
        if (leftIds != optionById.keys || rightKeys != optionByMatchKey.keys) {
            throw ExamValidationException("error.exam.invalid_answer_format")
        }

        var correctCount = 0
        val selections = pairs.map { pair ->
            val leftOption = optionById[pair.leftOptionId]
                ?: throw ExamValidationException("error.exam.invalid_answer_format")
            val matchedOption = optionByMatchKey[pair.rightMatchKey]
                ?: throw ExamValidationException("error.exam.invalid_answer_format")
            val isPairCorrect = leftOption.id == matchedOption.id
            if (isPairCorrect) correctCount++
            GradedSelectionItem(
                option = leftOption,
                matchedOption = matchedOption,
                selectedOrder = null,
                blankIndex = null,
                blankText = null,
                isItemCorrect = isPairCorrect
            )
        }

        val allCorrect = correctCount == options.size
        val earned = computeFractionalScore(allCorrect, allowPartialCredit, correctCount, options.size, maxPoints)

        return GradedAnswerResult(
            answerText = null,
            selectedBoolean = null,
            fileUrl = null,
            fileName = null,
            fileMimeType = null,
            fileSizeBytes = null,
            audioDurationSeconds = null,
            gradingStatus = AnswerGradingStatus.AUTO_GRADED,
            isCorrect = allCorrect,
            earnedPoints = earned,
            selections = selections
        )
    }

    private fun gradeOrdering(
        allowPartialCredit: Boolean,
        request: SubmitAnswerRequest,
        options: List<QuestionBankOption>,
        maxPoints: BigDecimal,
        forcedSubmit: Boolean
    ): GradedAnswerResult {
        if (options.isEmpty()) {
            throw ExamValidationException("error.exam.invalid_answer_format")
        }
        val orderedIds = request.orderedOptionIds.orEmpty()
        val optionById = options.associateBy { it.id }
        if (orderedIds.size != options.size) {
            if (forcedSubmit) {
                return emptyForcedResult()
            }
            throw ExamValidationException("error.exam.invalid_answer_format")
        }
        if (orderedIds.toSet() != optionById.keys) {
            throw ExamValidationException("error.exam.invalid_answer_format")
        }

        var correctCount = 0
        val selections = orderedIds.mapIndexed { index, optionId ->
            val option = optionById[optionId]
                ?: throw ExamValidationException("error.exam.invalid_answer_format")
            val selectedOrder = index + 1
            val isItemCorrect = option.correctOrder == selectedOrder
            if (isItemCorrect) correctCount++
            GradedSelectionItem(
                option = option,
                matchedOption = null,
                selectedOrder = selectedOrder,
                blankIndex = null,
                blankText = null,
                isItemCorrect = isItemCorrect
            )
        }

        val allCorrect = correctCount == options.size
        val earned = computeFractionalScore(allCorrect, allowPartialCredit, correctCount, options.size, maxPoints)

        return GradedAnswerResult(
            answerText = null,
            selectedBoolean = null,
            fileUrl = null,
            fileName = null,
            fileMimeType = null,
            fileSizeBytes = null,
            audioDurationSeconds = null,
            gradingStatus = AnswerGradingStatus.AUTO_GRADED,
            isCorrect = allCorrect,
            earnedPoints = earned,
            selections = selections
        )
    }

    private fun gradeFillInTheBlank(
        question: QuestionBank,
        request: SubmitAnswerRequest,
        acceptedAnswers: List<QuestionBankAcceptedAnswer>,
        maxPoints: BigDecimal,
        forcedSubmit: Boolean
    ): GradedAnswerResult {
        val expectedBlanks = textNormalizer.extractBlankIndices(question.questionText)
        val blankAnswers = request.blankAnswers.orEmpty()
        if (expectedBlanks.isEmpty()) {
            throw ExamValidationException("error.exam.invalid_answer_format")
        }
        if (blankAnswers.size != expectedBlanks.size) {
            if (forcedSubmit) {
                return if (question.isAutoGraded) emptyForcedResult() else emptyManualForcedResult()
            }
            throw ExamValidationException("error.exam.invalid_answer_format")
        }
        val byIndex = blankAnswers.associateBy { it.blankIndex }
        if (byIndex.keys != expectedBlanks.toSet()) {
            if (forcedSubmit) {
                return if (question.isAutoGraded) emptyForcedResult() else emptyManualForcedResult()
            }
            throw ExamValidationException("error.exam.invalid_answer_format")
        }
        if (forcedSubmit && expectedBlanks.any { byIndex[it]?.text?.trim().isNullOrEmpty() }) {
            return if (question.isAutoGraded) emptyForcedResult() else emptyManualForcedResult()
        }

        val acceptedByBlank = acceptedAnswers
            .groupBy { it.blankIndex }
            .mapValues { (_, list) -> list.map { it.normalizedText }.toSet() }

        var correctCount = 0
        val selections = expectedBlanks.map { blankIndex ->
            val rawText = byIndex[blankIndex]?.text?.trim()?.takeIf { it.isNotEmpty() }
                ?: throw ExamValidationException("error.exam.empty_answer_not_allowed")

            val itemCorrect = if (question.isAutoGraded) {
                val normalized = textNormalizer.normalize(
                    raw = rawText,
                    caseSensitive = question.caseSensitive,
                    normalizeArabic = question.normalizeArabic,
                    normalizeCopticDiacritics = question.normalizeCopticDiacritics
                )
                val accepted = acceptedByBlank[blankIndex].orEmpty()
                val matched = normalized in accepted
                if (matched) correctCount++
                matched
            } else {
                null
            }

            GradedSelectionItem(
                option = null,
                matchedOption = null,
                selectedOrder = null,
                blankIndex = blankIndex,
                blankText = rawText,
                isItemCorrect = itemCorrect
            )
        }

        if (!question.isAutoGraded) {
            return GradedAnswerResult(
                answerText = null,
                selectedBoolean = null,
                fileUrl = null,
                fileName = null,
                fileMimeType = null,
                fileSizeBytes = null,
                audioDurationSeconds = null,
                gradingStatus = AnswerGradingStatus.PENDING_MANUAL_REVIEW,
                isCorrect = null,
                earnedPoints = null,
                selections = selections
            )
        }

        val allCorrect = correctCount == expectedBlanks.size
        val earned = computeFractionalScore(
            allCorrect = allCorrect,
            allowPartialCredit = question.allowPartialCredit,
            correctCount = correctCount,
            totalCount = expectedBlanks.size,
            maxPoints = maxPoints
        )

        return GradedAnswerResult(
            answerText = null,
            selectedBoolean = null,
            fileUrl = null,
            fileName = null,
            fileMimeType = null,
            fileSizeBytes = null,
            audioDurationSeconds = null,
            gradingStatus = AnswerGradingStatus.AUTO_GRADED,
            isCorrect = allCorrect,
            earnedPoints = earned,
            selections = selections
        )
    }

    private fun gradeMedia(
        examId: Long,
        studentId: UUID,
        question: QuestionBank,
        request: SubmitAnswerRequest,
        isAudio: Boolean,
        forcedSubmit: Boolean
    ): GradedAnswerResult {
        val rawPath = request.fileUrl?.trim()?.takeIf { it.isNotEmpty() }
            ?: if (forcedSubmit) {
                return emptyManualForcedResult()
            } else {
                throw ExamValidationException("error.exam.invalid_answer_format")
            }

        val expectedPrefix = "exams/$examId/submissions/$studentId/q-${question.id}-"
        val normalizedPath = rawPath.trimStart('/')
        if (!normalizedPath.startsWith(expectedPrefix) || normalizedPath.contains("..") || normalizedPath.contains('\\')) {
            throw ExamValidationException("error.exam.invalid_file_url")
        }
        if (request.fileSizeBytes != null && request.fileSizeBytes <= 0L) {
            throw ExamValidationException("error.exam.invalid_answer_format")
        }
        if (isAudio) {
            val maxDuration = question.maxAudioDurationSeconds ?: DEFAULT_MAX_AUDIO_DURATION_SECONDS
            val duration = request.audioDurationSeconds
            if (duration == null || duration <= 0) {
                throw ExamValidationException("error.exam.invalid_answer_format")
            }
            if (duration > maxDuration) {
                throw ExamValidationException("error.exam.audio_duration_exceeded")
            }
        } else {
            val extension = normalizedPath.substringAfterLast('.', "").lowercase(Locale.ROOT)
            val allowedExtensions = ExamAllowedFileTypes.resolveAllowedExtensions(question.allowedFileTypes)
            if (extension.isEmpty() || extension !in allowedExtensions) {
                throw ExamValidationException("error.exam.invalid_file_type")
            }
        }

        return GradedAnswerResult(
            answerText = null,
            selectedBoolean = null,
            fileUrl = normalizedPath,
            fileName = request.fileName?.trim()?.takeIf { it.isNotEmpty() },
            fileMimeType = request.fileMimeType?.trim()?.takeIf { it.isNotEmpty() },
            fileSizeBytes = request.fileSizeBytes,
            audioDurationSeconds = if (isAudio) request.audioDurationSeconds else null,
            gradingStatus = AnswerGradingStatus.PENDING_MANUAL_REVIEW,
            isCorrect = null,
            earnedPoints = null,
            selections = emptyList()
        )
    }

    private fun emptyForcedResult(): GradedAnswerResult {
        return GradedAnswerResult(
            answerText = null,
            selectedBoolean = null,
            fileUrl = null,
            fileName = null,
            fileMimeType = null,
            fileSizeBytes = null,
            audioDurationSeconds = null,
            gradingStatus = AnswerGradingStatus.AUTO_GRADED,
            isCorrect = false,
            earnedPoints = BigDecimal.ZERO,
            selections = emptyList()
        )
    }

    private fun emptyManualForcedResult(): GradedAnswerResult {
        return GradedAnswerResult(
            answerText = null,
            selectedBoolean = null,
            fileUrl = null,
            fileName = null,
            fileMimeType = null,
            fileSizeBytes = null,
            audioDurationSeconds = null,
            gradingStatus = AnswerGradingStatus.PENDING_MANUAL_REVIEW,
            isCorrect = null,
            earnedPoints = null,
            selections = emptyList()
        )
    }

    private fun computeFractionalScore(
        allCorrect: Boolean,
        allowPartialCredit: Boolean,
        correctCount: Int,
        totalCount: Int,
        maxPoints: BigDecimal
    ): BigDecimal {
        if (allCorrect) return maxPoints
        if (!allowPartialCredit || totalCount <= 0 || correctCount <= 0) return BigDecimal.ZERO
        return maxPoints.multiply(BigDecimal(correctCount))
            .divide(BigDecimal(totalCount), 2, RoundingMode.HALF_UP)
    }

    private companion object {
        const val DEFAULT_MAX_AUDIO_DURATION_SECONDS = 120
    }
}
