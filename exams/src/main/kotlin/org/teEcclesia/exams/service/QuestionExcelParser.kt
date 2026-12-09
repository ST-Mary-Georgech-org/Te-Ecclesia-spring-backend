package org.teEcclesia.exams.service

import org.apache.poi.ss.usermodel.DataFormatter
import org.apache.poi.ss.usermodel.FormulaEvaluator
import org.apache.poi.ss.usermodel.Row
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.springframework.stereotype.Component
import org.springframework.web.multipart.MultipartFile
import org.teEcclesia.exams.api.dto.request.SaveBankQuestionAcceptedAnswerRequest
import org.teEcclesia.exams.api.dto.request.SaveBankQuestionOptionRequest
import org.teEcclesia.exams.api.dto.response.ParsedImportQuestionItemResponse
import org.teEcclesia.exams.engine.ExamAllowedFileTypes
import org.teEcclesia.exams.engine.TextNormalizer
import org.teEcclesia.exams.entity.QuestionTopic
import org.teEcclesia.exams.entity.QuestionTopicLesson
import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType
import org.teEcclesia.exams.exception.ExamValidationException
import org.teEcclesia.i18n.I18nService
import java.math.BigDecimal
import java.util.Locale

@Component
class QuestionExcelParser(
    private val textNormalizer: TextNormalizer,
    private val i18nService: I18nService
) {

    fun parse(
        file: MultipartFile,
        existingTopics: List<QuestionTopic>,
        existingLessons: List<QuestionTopicLesson>
    ): List<ParsedImportQuestionItemResponse> {
        validateFileMetadata(file)

        val topicsByName = existingTopics.associateBy { it.name.trim().lowercase(Locale.ROOT) }
        val lessonsByTopicAndNumber = existingLessons.associateBy { it.topic.id to it.lessonNumber }

        val workbook = try {
            file.inputStream.use { XSSFWorkbook(it) }
        } catch (_: Exception) {
            throw ExamValidationException("error.exam.invalid_excel_file")
        }

        workbook.use { wb ->
            if (wb.numberOfSheets == 0) {
                throw ExamValidationException("error.exam.invalid_excel_file")
            }
            val sheet = wb.getSheet(QuestionTemplateGenerator.QUESTIONS_SHEET) ?: wb.getSheetAt(0)
            val formatter = DataFormatter()
            val evaluator = wb.creationHelper.createFormulaEvaluator()

            val dataRows = mutableListOf<Row>()
            for (rowIdx in 1..sheet.lastRowNum) {
                val row = sheet.getRow(rowIdx) ?: continue
                if (!isRowEmpty(row, formatter, evaluator)) {
                    dataRows.add(row)
                }
            }

            if (dataRows.isEmpty()) {
                throw ExamValidationException("error.exam.excel_no_rows")
            }
            if (dataRows.size > MAX_IMPORT_ROWS) {
                throw ExamValidationException("error.exam.excel_too_many_rows")
            }

            return dataRows.map { row ->
                parseRow(row, formatter, evaluator, topicsByName, lessonsByTopicAndNumber)
            }
        }
    }

    private fun validateFileMetadata(file: MultipartFile) {
        if (file.isEmpty) {
            throw ExamValidationException("error.exam.empty_file")
        }
        if (file.size > MAX_FILE_SIZE_BYTES) {
            throw ExamValidationException("error.exam.file_too_large")
        }
        val filename = file.originalFilename?.lowercase(Locale.ROOT).orEmpty()
        if (!filename.endsWith(".xlsx")) {
            throw ExamValidationException("error.exam.invalid_excel_file")
        }
    }

    private fun isRowEmpty(
        row: Row,
        formatter: DataFormatter,
        evaluator: FormulaEvaluator
    ): Boolean {
        for (col in 0 until COLUMN_COUNT) {
            val cell = row.getCell(col) ?: continue
            val value = formatter.formatCellValue(cell, evaluator).trim()
            if (value.isNotEmpty()) {
                return false
            }
        }
        return true
    }

    private fun readCell(
        row: Row,
        col: Int,
        formatter: DataFormatter,
        evaluator: FormulaEvaluator
    ): String {
        val cell = row.getCell(col) ?: return ""
        return formatter.formatCellValue(cell, evaluator).trim()
    }

    private fun parseRow(
        row: Row,
        formatter: DataFormatter,
        evaluator: FormulaEvaluator,
        topicsByName: Map<String, QuestionTopic>,
        lessonsByTopicAndNumber: Map<Pair<Long, Int>, QuestionTopicLesson>
    ): ParsedImportQuestionItemResponse {
        val rowNumber = row.rowNum + 1
        val errorKeys = mutableListOf<String>()
        val warningKeys = mutableListOf<String>()

        val rawType = readCell(row, 0, formatter, evaluator)
        val questionType = QuestionType.entries.firstOrNull {
            it.name.equals(rawType, ignoreCase = true)
        }
        if (questionType == null) {
            errorKeys.add("error.exam.excel_invalid_question_type")
        }

        val rawDifficulty = readCell(row, 1, formatter, evaluator)
        val difficulty = QuestionDifficulty.entries.firstOrNull {
            it.name.equals(rawDifficulty, ignoreCase = true)
        }
        if (difficulty == null) {
            errorKeys.add("error.exam.excel_invalid_difficulty")
        }

        val rawTopic = readCell(row, 2, formatter, evaluator).ifEmpty { null }
        val matchedTopic = rawTopic?.let { topicsByName[it.lowercase(Locale.ROOT)] }
        val isNewTopic = rawTopic != null && matchedTopic == null
        if (isNewTopic) {
            warningKeys.add("warning.exam.import_new_topic")
        }

        val rawLessonNum = readCell(row, 3, formatter, evaluator)
        val rawLessonTitle = readCell(row, 4, formatter, evaluator).ifEmpty { null }
        var lessonNumber: Int? = null
        if (rawLessonNum.isNotEmpty()) {
            val parsedNum = rawLessonNum.toIntOrNull()
            if (parsedNum == null || parsedNum <= 0) {
                errorKeys.add("error.exam.excel_invalid_lesson_number")
            } else {
                lessonNumber = parsedNum
            }
        }

        if (lessonNumber != null && rawTopic == null) {
            errorKeys.add("error.exam.lesson_requires_topic")
        }

        val matchedLesson = if (matchedTopic != null && lessonNumber != null) {
            lessonsByTopicAndNumber[matchedTopic.id to lessonNumber]
        } else {
            null
        }
        val isNewLesson = rawTopic != null && lessonNumber != null && matchedLesson == null
        if (isNewLesson) {
            warningKeys.add("warning.exam.import_new_lesson")
        } else if (matchedLesson != null && rawLessonTitle != null) {
            warningKeys.add("warning.exam.import_existing_lesson_reused")
        }

        var questionText = readCell(row, 5, formatter, evaluator)
        if (questionText.isBlank()) {
            errorKeys.add("error.exam.invalid_question_text")
        } else if (questionType == QuestionType.FILL_IN_THE_BLANK) {
            questionText = normalizeBlankPlaceholders(questionText)
        }

        val rawPoints = readCell(row, 6, formatter, evaluator)
        val basePoints = if (rawPoints.isEmpty()) {
            BigDecimal("1.00")
        } else {
            rawPoints.toBigDecimalOrNull() ?: BigDecimal.ZERO
        }
        if (basePoints <= BigDecimal.ZERO) {
            errorKeys.add("error.exam.invalid_base_points")
        }

        val hint = readCell(row, 7, formatter, evaluator).ifEmpty { null }
        val rawOptionsOrPairs = readCell(row, 8, formatter, evaluator)
        val rawCorrectAnswer = readCell(row, 9, formatter, evaluator)

        val defaultAutoGraded = when (questionType) {
            QuestionType.ESSAY,
            QuestionType.FILE_UPLOAD,
            QuestionType.AUDIO_RECORDING -> false
            else -> true
        }
        val requestedAutoGraded = parseOptionalBoolean(readCell(row, 10, formatter, evaluator), defaultAutoGraded, errorKeys)
        val effectiveAutoGraded = when (questionType) {
            QuestionType.MULTIPLE_CHOICE_SINGLE,
            QuestionType.MULTIPLE_CHOICE_MULTI,
            QuestionType.TRUE_FALSE,
            QuestionType.MATCHING,
            QuestionType.ORDERING -> true
            QuestionType.SHORT_ANSWER,
            QuestionType.FILL_IN_THE_BLANK -> requestedAutoGraded
            QuestionType.ESSAY,
            QuestionType.FILE_UPLOAD,
            QuestionType.AUDIO_RECORDING -> false
            null -> requestedAutoGraded
        }

        val requestedPartialCredit = parseOptionalBoolean(readCell(row, 11, formatter, evaluator), false, errorKeys)
        val effectivePartialCredit = when (questionType) {
            QuestionType.MULTIPLE_CHOICE_MULTI,
            QuestionType.MATCHING,
            QuestionType.ORDERING,
            QuestionType.FILL_IN_THE_BLANK -> requestedPartialCredit
            else -> false
        }

        val requestedShuffle = parseOptionalBoolean(readCell(row, 12, formatter, evaluator), true, errorKeys)
        val effectiveShuffle = questionType in SHUFFLEABLE_TYPES && requestedShuffle

        val normalizeArabic = parseOptionalBoolean(readCell(row, 13, formatter, evaluator), true, errorKeys)
        val normalizeCoptic = parseOptionalBoolean(readCell(row, 14, formatter, evaluator), false, errorKeys)
        val caseSensitive = parseOptionalBoolean(readCell(row, 15, formatter, evaluator), false, errorKeys)
        val rawAllowedFileTypes = readCell(row, 16, formatter, evaluator).ifEmpty { null }
        val rawMaxAudioSeconds = readCell(row, 17, formatter, evaluator)

        var correctBoolean: Boolean? = null
        var allowedFileTypes: String? = null
        var maxAudioDurationSeconds: Int? = null
        val options = mutableListOf<SaveBankQuestionOptionRequest>()
        val acceptedAnswers = mutableListOf<SaveBankQuestionAcceptedAnswerRequest>()

        when (questionType) {
            QuestionType.MULTIPLE_CHOICE_SINGLE -> {
                val parsedOptions = splitPipe(rawOptionsOrPairs)
                if (parsedOptions.size < 2) {
                    errorKeys.add("error.exam.invalid_options")
                } else {
                    val correctIndices = resolveMcqIndices(rawCorrectAnswer, parsedOptions)
                    if (correctIndices.size != 1) {
                        errorKeys.add("error.exam.invalid_correct_option")
                    }
                    parsedOptions.forEachIndexed { idx, text ->
                        options.add(
                            SaveBankQuestionOptionRequest(
                                optionText = text,
                                imageUrl = null,
                                matchText = null,
                                displayOrder = idx + 1,
                                correctOrder = null,
                                isCorrect = (idx + 1) in correctIndices
                            )
                        )
                    }
                }
            }

            QuestionType.MULTIPLE_CHOICE_MULTI -> {
                val parsedOptions = splitPipe(rawOptionsOrPairs)
                if (parsedOptions.size < 2) {
                    errorKeys.add("error.exam.invalid_options")
                } else {
                    val correctIndices = resolveMcqIndices(rawCorrectAnswer, parsedOptions)
                    if (correctIndices.isEmpty()) {
                        errorKeys.add("error.exam.invalid_correct_option")
                    }
                    parsedOptions.forEachIndexed { idx, text ->
                        options.add(
                            SaveBankQuestionOptionRequest(
                                optionText = text,
                                imageUrl = null,
                                matchText = null,
                                displayOrder = idx + 1,
                                correctOrder = null,
                                isCorrect = (idx + 1) in correctIndices
                            )
                        )
                    }
                }
            }

            QuestionType.TRUE_FALSE -> {
                correctBoolean = parseBooleanLiteral(rawCorrectAnswer)
                if (correctBoolean == null) {
                    errorKeys.add("error.exam.invalid_true_false_answer")
                }
            }

            QuestionType.MATCHING -> {
                val pairs = splitPipe(rawOptionsOrPairs)
                if (pairs.size < 2) {
                    errorKeys.add("error.exam.invalid_matching_pairs")
                } else {
                    var validPairs = true
                    pairs.forEachIndexed { idx, pairRaw ->
                        val parts = pairRaw.split("::", limit = 2)
                        val left = parts.getOrNull(0)?.trim().orEmpty()
                        val right = parts.getOrNull(1)?.trim().orEmpty()
                        if (left.isEmpty() || right.isEmpty()) {
                            validPairs = false
                        } else {
                            options.add(
                                SaveBankQuestionOptionRequest(
                                    optionText = left,
                                    imageUrl = null,
                                    matchText = right,
                                    displayOrder = idx + 1,
                                    correctOrder = null,
                                    isCorrect = false
                                )
                            )
                        }
                    }
                    if (!validPairs || options.size < 2) {
                        errorKeys.add("error.exam.invalid_matching_pairs")
                        options.clear()
                    }
                }
            }

            QuestionType.ORDERING -> {
                val items = splitPipe(rawOptionsOrPairs)
                if (items.size < 2) {
                    errorKeys.add("error.exam.invalid_ordering_items")
                } else {
                    val orderList = if (rawCorrectAnswer.isBlank()) {
                        (1..items.size).toList()
                    } else {
                        val parsed = rawCorrectAnswer.split(",").mapNotNull { it.trim().toIntOrNull() }
                        if (parsed.size != items.size || parsed.sorted() != (1..items.size).toList()) {
                            errorKeys.add("error.exam.excel_invalid_ordering_answer")
                            (1..items.size).toList()
                        } else {
                            parsed
                        }
                    }
                    items.forEachIndexed { idx, text ->
                        options.add(
                            SaveBankQuestionOptionRequest(
                                optionText = text,
                                imageUrl = null,
                                matchText = null,
                                displayOrder = idx + 1,
                                correctOrder = orderList[idx],
                                isCorrect = false
                            )
                        )
                    }
                }
            }

            QuestionType.SHORT_ANSWER -> {
                val answers = splitPipe(rawCorrectAnswer)
                answers.forEach { text ->
                    acceptedAnswers.add(SaveBankQuestionAcceptedAnswerRequest(blankIndex = 0, acceptedText = text))
                }
                if (effectiveAutoGraded) {
                    val hasValid = acceptedAnswers.any {
                        textNormalizer.normalize(
                            raw = it.acceptedText,
                            caseSensitive = caseSensitive,
                            normalizeArabic = normalizeArabic,
                            normalizeCopticDiacritics = normalizeCoptic
                        ).isNotBlank()
                    }
                    if (!hasValid) {
                        errorKeys.add("error.exam.invalid_accepted_answers")
                    }
                }
            }

            QuestionType.FILL_IN_THE_BLANK -> {
                val blankIndices = textNormalizer.extractBlankIndices(questionText)
                if (blankIndices.isEmpty() || blankIndices != (1..blankIndices.size).toList()) {
                    errorKeys.add("error.exam.invalid_fill_blanks")
                } else {
                    val blankGroups = rawCorrectAnswer.split(";").map { it.trim() }.filter { it.isNotEmpty() }
                    blankGroups.forEachIndexed { idx, group ->
                        val blankIndex = idx + 1
                        if (blankIndex <= blankIndices.size) {
                            splitPipe(group).forEach { synonym ->
                                acceptedAnswers.add(
                                    SaveBankQuestionAcceptedAnswerRequest(
                                        blankIndex = blankIndex,
                                        acceptedText = synonym
                                    )
                                )
                            }
                        }
                    }
                    if (effectiveAutoGraded) {
                        val answersByBlank = acceptedAnswers
                            .filter {
                                textNormalizer.normalize(
                                    raw = it.acceptedText,
                                    caseSensitive = caseSensitive,
                                    normalizeArabic = normalizeArabic,
                                    normalizeCopticDiacritics = normalizeCoptic
                                ).isNotBlank()
                            }
                            .groupBy { it.blankIndex }
                        val allCovered = blankIndices.all { !answersByBlank[it].isNullOrEmpty() }
                        if (!allCovered) {
                            errorKeys.add("error.exam.invalid_accepted_answers")
                        }
                    }
                }
            }

            QuestionType.FILE_UPLOAD -> {
                try {
                    allowedFileTypes = ExamAllowedFileTypes.validateAndNormalize(rawAllowedFileTypes)
                } catch (ex: ExamValidationException) {
                    errorKeys.add(ex.message ?: "error.exam.invalid_file_type")
                }
            }

            QuestionType.AUDIO_RECORDING -> {
                val duration = if (rawMaxAudioSeconds.isEmpty()) {
                    DEFAULT_AUDIO_SECONDS
                } else {
                    rawMaxAudioSeconds.toIntOrNull()
                }
                if (duration == null || duration !in 10..300) {
                    errorKeys.add("error.exam.invalid_audio_duration")
                } else {
                    maxAudioDurationSeconds = duration
                }
            }

            QuestionType.ESSAY, null -> Unit
        }

        val localizedErrors = errorKeys.distinct().map { i18nService.getMessage(it) }
        val localizedWarnings = warningKeys.distinct().map { i18nService.getMessage(it) }

        return ParsedImportQuestionItemResponse(
            rowNumber = rowNumber,
            topicId = matchedTopic?.id,
            topicName = matchedTopic?.name ?: rawTopic,
            lessonId = matchedLesson?.id,
            lessonNumber = lessonNumber,
            lessonTitle = matchedLesson?.title ?: rawLessonTitle,
            isNewTopic = isNewTopic,
            isNewLesson = isNewLesson,
            questionType = questionType,
            difficulty = difficulty,
            questionText = questionText,
            basePoints = basePoints,
            hint = hint,
            isAutoGraded = effectiveAutoGraded,
            shuffleOptions = effectiveShuffle,
            allowPartialCredit = effectivePartialCredit,
            correctBoolean = correctBoolean,
            caseSensitive = caseSensitive,
            normalizeArabic = normalizeArabic,
            normalizeCopticDiacritics = normalizeCoptic,
            allowedFileTypes = allowedFileTypes,
            maxAudioDurationSeconds = maxAudioDurationSeconds,
            options = options,
            acceptedAnswers = acceptedAnswers,
            valid = localizedErrors.isEmpty(),
            errors = localizedErrors,
            warnings = localizedWarnings
        )
    }

    private fun normalizeBlankPlaceholders(text: String): String {
        if (textNormalizer.extractBlankIndices(text).isNotEmpty()) {
            return text
        }
        var counter = 0
        return UNDERSCORE_BLANK_REGEX.replace(text) {
            counter += 1
            "{{$counter}}"
        }
    }

    private fun splitPipe(raw: String): List<String> {
        return raw.split("|").map { it.trim() }.filter { it.isNotEmpty() }
    }

    private fun resolveMcqIndices(rawCorrect: String, options: List<String>): Set<Int> {
        if (rawCorrect.isBlank()) {
            return emptySet()
        }
        val tokens = if ("|" in rawCorrect) {
            rawCorrect.split("|").map { it.trim() }.filter { it.isNotEmpty() }
        } else {
            rawCorrect.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        }
        val result = mutableSetOf<Int>()
        for (token in tokens) {
            val index = token.toIntOrNull()
            if (index != null) {
                if (index in 1..options.size) {
                    result.add(index)
                } else {
                    return emptySet()
                }
            } else {
                val matchedIdx = options.indexOfFirst { it.equals(token, ignoreCase = true) }
                if (matchedIdx >= 0) {
                    result.add(matchedIdx + 1)
                } else {
                    return emptySet()
                }
            }
        }
        return result
    }

    private fun parseOptionalBoolean(
        raw: String,
        defaultValue: Boolean,
        errorKeys: MutableList<String>
    ): Boolean {
        if (raw.isBlank()) {
            return defaultValue
        }
        val parsed = parseBooleanLiteral(raw)
        if (parsed == null) {
            errorKeys.add("error.exam.excel_invalid_boolean")
            return defaultValue
        }
        return parsed
    }

    private fun parseBooleanLiteral(raw: String): Boolean? {
        return when (raw.trim().lowercase(Locale.ROOT)) {
            "true", "t", "1", "yes", "y", "صح", "صحيح", "نعم" -> true
            "false", "f", "0", "no", "n", "خطأ", "خطا", "غلط", "لا" -> false
            else -> null
        }
    }

    private companion object {
        const val MAX_FILE_SIZE_BYTES = 5L * 1024L * 1024L
        const val MAX_IMPORT_ROWS = 500
        const val COLUMN_COUNT = 18
        const val DEFAULT_AUDIO_SECONDS = 120
        val UNDERSCORE_BLANK_REGEX = Regex("_{2,}")
        val SHUFFLEABLE_TYPES = setOf(
            QuestionType.MULTIPLE_CHOICE_SINGLE,
            QuestionType.MULTIPLE_CHOICE_MULTI
        )
    }
}
