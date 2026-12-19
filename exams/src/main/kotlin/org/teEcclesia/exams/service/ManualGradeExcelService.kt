package org.teEcclesia.exams.service

import org.apache.poi.ss.usermodel.BorderStyle
import org.apache.poi.ss.usermodel.Cell
import org.apache.poi.ss.usermodel.CellType
import org.apache.poi.ss.usermodel.DataFormatter
import org.apache.poi.ss.usermodel.FillPatternType
import org.apache.poi.ss.usermodel.HorizontalAlignment
import org.apache.poi.ss.usermodel.IndexedColors
import org.apache.poi.ss.usermodel.Row
import org.apache.poi.ss.usermodel.VerticalAlignment
import org.apache.poi.ss.usermodel.WorkbookFactory
import org.apache.poi.ss.util.CellRangeAddress
import org.apache.poi.xssf.streaming.SXSSFWorkbook
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.multipart.MultipartFile
import org.teEcclesia.exams.api.dto.request.ConfirmManualGradeImportRequest
import org.teEcclesia.exams.api.dto.response.ManualGradeImportConfirmResponse
import org.teEcclesia.exams.api.dto.response.ManualGradeImportPreviewResponse
import org.teEcclesia.exams.api.dto.response.ParsedManualGradeImportItemResponse
import org.teEcclesia.exams.entity.ExamAnswer
import org.teEcclesia.exams.entity.ExamAttempt
import org.teEcclesia.exams.entity.ExamGradingLog
import org.teEcclesia.exams.entity.ExamGradingLogItem
import org.teEcclesia.exams.entity.enums.AnswerGradingStatus
import org.teEcclesia.exams.entity.enums.ExamAttemptStatus
import org.teEcclesia.exams.entity.enums.ExamType
import org.teEcclesia.exams.entity.enums.GradingActionType
import org.teEcclesia.exams.entity.enums.ManualGradingExportScope
import org.teEcclesia.exams.entity.enums.QuestionType
import org.teEcclesia.exams.entity.enums.SubmissionGradingStatus
import org.teEcclesia.exams.exception.ExamNotFoundException
import org.teEcclesia.exams.exception.ExamValidationException
import org.teEcclesia.exams.repository.ExamAnswerRepository
import org.teEcclesia.exams.repository.ExamAttemptRepository
import org.teEcclesia.exams.repository.ExamGradingLogItemRepository
import org.teEcclesia.exams.repository.ExamGradingLogRepository
import org.teEcclesia.exams.repository.ExamRepository
import org.teEcclesia.exams.repository.projection.ManualGradingExportRowProjection
import org.teEcclesia.i18n.I18nService
import org.teEcclesia.identity.repository.UserRepository
import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.util.UUID

@Service
class ManualGradeExcelService(
    private val examRepository: ExamRepository,
    private val examAnswerRepository: ExamAnswerRepository,
    private val examAttemptRepository: ExamAttemptRepository,
    private val examGradingLogRepository: ExamGradingLogRepository,
    private val examGradingLogItemRepository: ExamGradingLogItemRepository,
    private val userRepository: UserRepository,
    private val i18nService: I18nService
) {

    @Transactional(readOnly = true)
    fun exportManualGradingSheet(
        examId: Long,
        scope: ManualGradingExportScope
    ): ByteArray {
        val exam = examRepository.findDetailedById(examId) ?: throw ExamNotFoundException()
        if (exam.examType != ExamType.ONLINE) {
            throw ExamValidationException("error.exam.manual_grade_exam_not_online")
        }

        val statuses = when (scope) {
            ManualGradingExportScope.PENDING_ONLY -> listOf(AnswerGradingStatus.PENDING_MANUAL_REVIEW)
            ManualGradingExportScope.ALL -> listOf(
                AnswerGradingStatus.PENDING_MANUAL_REVIEW,
                AnswerGradingStatus.MANUALLY_GRADED
            )
        }

        val workbook = SXSSFWorkbook(100)
        try {
            val sheet = workbook.createSheet(SHEET_NAME)
            sheet.isRightToLeft = true

            val headerStyle = workbook.createCellStyle().apply {
                fillForegroundColor = IndexedColors.DARK_BLUE.index
                fillPattern = FillPatternType.SOLID_FOREGROUND
                alignment = HorizontalAlignment.CENTER
                verticalAlignment = VerticalAlignment.CENTER
                wrapText = true
                setFont(
                    workbook.createFont().apply {
                        bold = true
                        color = IndexedColors.WHITE.index
                    }
                )
            }

            val scoreHeaderStyle = workbook.createCellStyle().apply {
                fillForegroundColor = IndexedColors.DARK_GREEN.index
                fillPattern = FillPatternType.SOLID_FOREGROUND
                alignment = HorizontalAlignment.CENTER
                verticalAlignment = VerticalAlignment.CENTER
                wrapText = true
                setFont(
                    workbook.createFont().apply {
                        bold = true
                        color = IndexedColors.WHITE.index
                    }
                )
            }

            val wrapCellStyle = workbook.createCellStyle().apply {
                wrapText = true
                verticalAlignment = VerticalAlignment.TOP
            }

            val scoreInputStyle = workbook.createCellStyle().apply {
                fillForegroundColor = IndexedColors.LIGHT_GREEN.index
                fillPattern = FillPatternType.SOLID_FOREGROUND
                alignment = HorizontalAlignment.CENTER
                verticalAlignment = VerticalAlignment.CENTER
                borderTop = BorderStyle.THIN
                borderBottom = BorderStyle.THIN
                borderLeft = BorderStyle.THIN
                borderRight = BorderStyle.THIN
            }

            val headers = listOf(
                "answer_id",
                "كود الطالب (Student Code)",
                "اسم الطالب (Student Name)",
                "السنة الدراسية (Year)",
                "رقم السؤال (Question #)",
                "الموضوع / الدرس (Topic / Lesson)",
                "نوع السؤال (Question Type)",
                "نص السؤال (Question Text)",
                "صورة السؤال (Question Image)",
                "إجابة الطالب (Student Answer)",
                "الدرجة العظمى (Max Score)",
                "حالة التصحيح (Status)",
                "الدرجة المستحقة (Earned Score)"
            )

            val headerRow = sheet.createRow(0)
            headerRow.heightInPoints = 28f
            headers.forEachIndexed { index, title ->
                val cell = headerRow.createCell(index)
                cell.setCellValue(title)
                cell.cellStyle = if (index == SCORE_COLUMN_INDEX) scoreHeaderStyle else headerStyle
            }

            var rowIndex = 1
            var pageNumber = 0
            do {
                val page = examAnswerRepository.findManualGradingExportRows(
                    examId = examId,
                    submittedStatus = ExamAttemptStatus.SUBMITTED,
                    statuses = statuses,
                    pageable = PageRequest.of(pageNumber, PAGE_CHUNK_SIZE)
                )
                for (item in page.content) {
                    if (rowIndex > MAX_EXPORT_ROWS) break
                    val row = sheet.createRow(rowIndex++)
                    row.createCell(ANSWER_ID_COLUMN_INDEX).setCellValue(item.getAnswerId().toDouble())
                    row.createCell(1).setCellValue(item.getStudentCode().orEmpty())
                    row.createCell(2).setCellValue(item.getStudentName())
                    row.createCell(3).setCellValue(item.getDeaconsYearName().orEmpty())
                    row.createCell(4).setCellValue(item.getQuestionOrder().toDouble())
                    row.createCell(5).setCellValue(formatTopicAndLesson(item))
                    row.createCell(6).setCellValue(formatQuestionType(item.getQuestionType()))

                    val questionCell = row.createCell(7)
                    questionCell.setCellValue(item.getQuestionText())
                    questionCell.cellStyle = wrapCellStyle

                    row.createCell(8).setCellValue(item.getQuestionImageUrl().orEmpty())

                    val answerCell = row.createCell(9)
                    answerCell.setCellValue(formatStudentAnswer(item))
                    answerCell.cellStyle = wrapCellStyle

                    row.createCell(10).setCellValue(item.getScaledPoints().toDouble())
                    row.createCell(11).setCellValue(formatGradingStatus(item.getGradingStatus()))

                    val scoreCell = row.createCell(SCORE_COLUMN_INDEX)
                    scoreCell.cellStyle = scoreInputStyle
                    if (item.getGradingStatus() == AnswerGradingStatus.MANUALLY_GRADED) {
                        item.getEarnedPoints()?.let { scoreCell.setCellValue(it.toDouble()) }
                    }
                }
                pageNumber++
            } while (page.hasNext() && rowIndex <= MAX_EXPORT_ROWS)

            sheet.createFreezePane(0, 1)
            sheet.setAutoFilter(CellRangeAddress(0, maxOf(rowIndex - 1, 1), 0, SCORE_COLUMN_INDEX))

            val columnWidths = listOf(
                14, 16, 26, 18, 12, 26, 22, 48, 32, 52, 16, 22, 22
            )
            columnWidths.forEachIndexed { index, width ->
                sheet.setColumnWidth(index, width * 256)
            }

            val instructionsSheet = workbook.createSheet(INSTRUCTIONS_SHEET_NAME)
            instructionsSheet.isRightToLeft = true
            val instructions = listOf(
                "الامتحان / Exam: ${exam.title}",
                "1. لا تقم بتعديل عمود answer_id (العمود الأول) لأنه يُستخدم لربط كل درجة بإجابة الطالب تلقائياً عند إعادة الرفع.",
                "2. اكتب الدرجة المستحقة في العمود الأخير (الدرجة المستحقة / Earned Score) بحيث تكون بين 0 والدرجة العظمى للسؤال (بحد أقصى رقمين عشريين).",
                "3. يمكنك ترك خانة الدرجة فارغة لأي صف لم تقم بتصحيحه بعد، وسيتم تجاهله تلقائياً عند الرفع (يمكن التصحيح والرفع على دفعات).",
                "4. إذا كان السؤال يحتوي على ملف أو تسجيل صوتي، ستجد الرابط في عمود إجابة الطالب.",
                "5. Do not edit the answer_id column (Column 1). Enter scores in the last column (0 to Max Score, max 2 decimal places). Blank score rows are skipped automatically."
            )
            instructions.forEachIndexed { index, line ->
                instructionsSheet.createRow(index).createCell(0).setCellValue(line)
            }
            instructionsSheet.setColumnWidth(0, 95 * 256)

            val output = ByteArrayOutputStream()
            workbook.write(output)
            return output.toByteArray()
        } finally {
            workbook.dispose()
            workbook.close()
        }
    }

    @Transactional(readOnly = true)
    fun previewImport(examId: Long, file: MultipartFile): ManualGradeImportPreviewResponse {
        val exam = examRepository.findDetailedById(examId) ?: throw ExamNotFoundException()
        if (exam.examType != ExamType.ONLINE) {
            throw ExamValidationException("error.exam.manual_grade_exam_not_online")
        }
        validateFile(file)

        val formatter = DataFormatter()
        val parsedRows = mutableListOf<ParsedManualGradeRow>()
        var skippedEmptyRowsCount = 0

        file.inputStream.use { inputStream ->
            WorkbookFactory.create(inputStream).use { workbook ->
                val sheet = workbook.getSheet(SHEET_NAME) ?: workbook.getSheetAt(0)
                val lastRowNum = sheet.lastRowNum
                for (r in 1..lastRowNum) {
                    val row = sheet.getRow(r) ?: continue
                    val rawAnswerId = readCellText(row, ANSWER_ID_COLUMN_INDEX, formatter).trim()
                    val rawScore = readCellText(row, SCORE_COLUMN_INDEX, formatter).trim()

                    if (rawScore.isBlank()) {
                        if (rawAnswerId.isNotBlank()) {
                            skippedEmptyRowsCount++
                        }
                        continue
                    }

                    if (parsedRows.size >= MAX_IMPORT_ROWS) {
                        throw ExamValidationException("error.exam.excel_row_limit_exceeded")
                    }

                    val parsedAnswerId = parsePositiveLong(rawAnswerId)
                    parsedRows.add(
                        ParsedManualGradeRow(
                            rowNumber = r + 1,
                            rawAnswerId = rawAnswerId,
                            answerId = parsedAnswerId,
                            rawScore = rawScore
                        )
                    )
                }
            }
        }

        val answerIds = parsedRows.mapNotNull { it.answerId }.distinct()
        val answersById = if (answerIds.isEmpty()) {
            emptyMap()
        } else {
            examAnswerRepository.findDetailedByIdInAndAttemptExamId(answerIds, examId)
                .associateBy { it.id }
        }

        val seenAnswerIds = mutableSetOf<Long>()
        val items = mutableListOf<ParsedManualGradeImportItemResponse>()
        var unchangedCount = 0
        var overwriteWarningCount = 0

        for (parsed in parsedRows) {
            val errors = mutableListOf<String>()
            val warnings = mutableListOf<String>()

            if (parsed.rawAnswerId.isBlank()) {
                errors.add(i18nService.getMessage("error.exam.manual_grade_answer_id_required"))
            } else if (parsed.answerId == null) {
                errors.add(i18nService.getMessage("error.exam.manual_grade_answer_id_invalid"))
            } else if (!seenAnswerIds.add(parsed.answerId)) {
                errors.add(i18nService.getMessage("error.exam.manual_grade_duplicate_answer_id"))
            }

            val answer = parsed.answerId?.let { answersById[it] }
            if (parsed.answerId != null) {
                if (answer == null ||
                    answer.attempt.attemptStatus != ExamAttemptStatus.SUBMITTED ||
                    !isManualGradingEligible(answer)
                ) {
                    errors.add(i18nService.getMessage("error.exam.manual_grade_answer_not_found"))
                } else if (answer.attempt.archivedAt != null) {
                    errors.add(i18nService.getMessage("error.exam.manual_grade_attempt_archived"))
                }
            }

            val normalizedScore = parseScore(parsed.rawScore)
            if (normalizedScore == null) {
                errors.add(i18nService.getMessage("error.exam.manual_grade_score_invalid"))
            } else if (answer != null) {
                val maxPoints = answer.attemptQuestion.scaledPoints
                if (normalizedScore < BigDecimal.ZERO || normalizedScore > maxPoints) {
                    errors.add(
                        i18nService.getMessage(
                            key = "error.exam.manual_grade_score_out_of_range",
                            args = arrayOf(formatDecimal(maxPoints))
                        )
                    )
                }
            }

            if (errors.isEmpty() && answer != null && normalizedScore != null) {
                val currentEarned = answer.earnedPoints
                if (answer.gradingStatus == AnswerGradingStatus.MANUALLY_GRADED &&
                    currentEarned != null &&
                    currentEarned.compareTo(normalizedScore) == 0
                ) {
                    unchangedCount++
                    continue
                }
                if (answer.gradingStatus == AnswerGradingStatus.MANUALLY_GRADED && currentEarned != null) {
                    overwriteWarningCount++
                    warnings.add(
                        i18nService.getMessage(
                            key = "warning.exam.manual_grade_overwrite",
                            args = arrayOf(formatDecimal(currentEarned), formatDecimal(normalizedScore))
                        )
                    )
                }
            }

            items.add(
                ParsedManualGradeImportItemResponse(
                    rowNumber = parsed.rowNumber,
                    answerId = parsed.answerId,
                    studentCode = answer?.attempt?.user?.code,
                    studentName = answer?.attempt?.user?.displayName,
                    questionOrder = answer?.attemptQuestion?.questionOrder,
                    questionText = answer?.question?.questionText?.take(PREVIEW_TEXT_LIMIT),
                    answerPreview = answer?.let(::formatAnswerPreview),
                    maxPoints = answer?.attemptQuestion?.scaledPoints,
                    currentEarnedPoints = answer?.earnedPoints,
                    newEarnedPoints = normalizedScore,
                    valid = errors.isEmpty(),
                    errors = errors,
                    warnings = warnings
                )
            )
        }

        val validCount = items.count { it.valid }
        return ManualGradeImportPreviewResponse(
            examId = examId,
            totalRows = items.size,
            validCount = validCount,
            invalidCount = items.size - validCount,
            skippedEmptyRowsCount = skippedEmptyRowsCount,
            unchangedCount = unchangedCount,
            overwriteWarningCount = overwriteWarningCount,
            items = items
        )
    }

    @Transactional
    fun confirmImport(
        adminId: UUID,
        examId: Long,
        request: ConfirmManualGradeImportRequest
    ): ManualGradeImportConfirmResponse {
        val exam = examRepository.findDetailedById(examId) ?: throw ExamNotFoundException()
        if (exam.examType != ExamType.ONLINE) {
            throw ExamValidationException("error.exam.manual_grade_exam_not_online")
        }
        if (request.grades.isEmpty()) {
            throw ExamValidationException("error.exam.manual_grade_import_empty")
        }
        if (request.grades.map { it.answerId }.distinct().size != request.grades.size) {
            throw ExamValidationException("error.exam.manual_grade_duplicate_answer_id")
        }

        val answerIds = request.grades.map { it.answerId }
        val targetAnswersById = examAnswerRepository.findDetailedByIdInAndAttemptExamId(answerIds, examId)
            .associateBy { it.id }

        val updatedAnswersByAttemptId = linkedMapOf<UUID, MutableList<Pair<ExamAnswer, ExamAnswer>>>()
        var skippedUnchangedCount = 0

        for (gradeReq in request.grades) {
            val existing = targetAnswersById[gradeReq.answerId]
                ?: throw ExamValidationException("error.exam.manual_grade_answer_not_found")
            if (existing.attempt.attemptStatus != ExamAttemptStatus.SUBMITTED || !isManualGradingEligible(existing)) {
                throw ExamValidationException("error.exam.manual_grade_answer_not_found")
            }
            if (existing.attempt.archivedAt != null) {
                throw ExamValidationException("error.exam.manual_grade_attempt_archived")
            }
            val maxPoints = existing.attemptQuestion.scaledPoints
            if (gradeReq.earnedPoints.stripTrailingZeros().scale() > 2 ||
                gradeReq.earnedPoints < BigDecimal.ZERO ||
                gradeReq.earnedPoints > maxPoints
            ) {
                throw ExamValidationException("error.exam.invalid_grade_points")
            }

            val normalizedPoints = gradeReq.earnedPoints.setScale(2, RoundingMode.HALF_UP)
            val existingEarned = existing.earnedPoints
            if (existing.gradingStatus == AnswerGradingStatus.MANUALLY_GRADED &&
                existingEarned != null &&
                existingEarned.compareTo(normalizedPoints) == 0
            ) {
                skippedUnchangedCount++
                continue
            }

            val updated = existing.copy(
                gradingStatus = AnswerGradingStatus.MANUALLY_GRADED,
                isCorrect = normalizedPoints.compareTo(maxPoints) == 0,
                earnedPoints = normalizedPoints
            )
            updatedAnswersByAttemptId
                .getOrPut(existing.attempt.id) { mutableListOf() }
                .add(existing to updated)
        }

        if (updatedAnswersByAttemptId.isEmpty()) {
            return ManualGradeImportConfirmResponse(
                gradedAnswersCount = 0,
                updatedAttemptsCount = 0,
                fullyGradedAttemptsCount = 0,
                skippedUnchangedCount = skippedUnchangedCount
            )
        }

        val allUpdatedAnswers = updatedAnswersByAttemptId.values.flatten().map { it.second }
        val savedUpdatedAnswersById = examAnswerRepository.saveAll(allUpdatedAnswers).associateBy { it.id }

        val affectedAttemptIds = updatedAnswersByAttemptId.keys
        val allAttemptAnswersByAttemptId = examAnswerRepository
            .findByAttemptIdInOrderByAttemptQuestionQuestionOrderAsc(affectedAttemptIds)
            .groupBy { it.attempt.id }

        val now = Instant.now()
        val adminRef = userRepository.getReferenceById(adminId)
        val attemptsToSave = mutableListOf<ExamAttempt>()
        val logEntriesToPrepare = mutableListOf<Triple<ExamAttempt, ExamAttempt, List<Pair<ExamAnswer, ExamAnswer>>>>()

        for ((attemptId, changedPairs) in updatedAnswersByAttemptId) {
            val originalAttempt = changedPairs.first().first.attempt
            val attemptAnswers = allAttemptAnswersByAttemptId[attemptId].orEmpty()
            val mergedAnswers = attemptAnswers.map { savedUpdatedAnswersById[it.id] ?: it }
            val (newGradingStatus, autoScore, newManualScore, newTotalScore) = calculateAttemptScores(mergedAnswers)

            val updatedAttempt = originalAttempt.copy(
                gradingStatus = newGradingStatus,
                autoGradedScore = autoScore,
                manualGradedScore = newManualScore,
                totalScore = newTotalScore,
                gradedBy = adminRef,
                gradedAt = now
            )
            attemptsToSave.add(updatedAttempt)
            logEntriesToPrepare.add(Triple(originalAttempt, updatedAttempt, changedPairs))
        }

        val savedAttemptsById = examAttemptRepository.saveAll(attemptsToSave).associateBy { it.id }

        val logsToSave = logEntriesToPrepare.map { (beforeAttempt, afterAttempt, _) ->
            val persistedAttempt = savedAttemptsById[afterAttempt.id] ?: afterAttempt
            ExamGradingLog(
                attempt = persistedAttempt,
                actionType = GradingActionType.MANUAL_GRADE,
                actor = adminRef,
                previousMaxScore = beforeAttempt.maxPossibleScore,
                newMaxScore = persistedAttempt.maxPossibleScore,
                previousTotalScore = beforeAttempt.totalScore,
                newTotalScore = persistedAttempt.totalScore,
                createdAt = now
            )
        }
        val savedLogs = examGradingLogRepository.saveAll(logsToSave)

        val logItemsToSave = mutableListOf<ExamGradingLogItem>()
        savedLogs.forEachIndexed { index, savedLog ->
            val changedPairs = logEntriesToPrepare[index].third
            for ((beforeAnswer, afterAnswer) in changedPairs) {
                val persistedAnswer = savedUpdatedAnswersById[afterAnswer.id] ?: afterAnswer
                logItemsToSave.add(
                    ExamGradingLogItem(
                        log = savedLog,
                        answer = persistedAnswer,
                        questionOrder = persistedAnswer.attemptQuestion.questionOrder,
                        previousPoints = beforeAnswer.earnedPoints,
                        newPoints = persistedAnswer.earnedPoints,
                        previousFeedback = beforeAnswer.graderFeedback,
                        newFeedback = persistedAnswer.graderFeedback
                    )
                )
            }
        }
        if (logItemsToSave.isNotEmpty()) {
            examGradingLogItemRepository.saveAll(logItemsToSave)
        }

        val fullyGradedCount = savedAttemptsById.values.count {
            it.gradingStatus == SubmissionGradingStatus.FULLY_GRADED
        }

        return ManualGradeImportConfirmResponse(
            gradedAnswersCount = allUpdatedAnswers.size,
            updatedAttemptsCount = savedAttemptsById.size,
            fullyGradedAttemptsCount = fullyGradedCount,
            skippedUnchangedCount = skippedUnchangedCount
        )
    }

    private fun calculateAttemptScores(answers: List<ExamAnswer>): AttemptScoreSummary {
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

    private fun isManualGradingEligible(answer: ExamAnswer): Boolean {
        return !answer.question.isAutoGraded ||
            answer.gradingStatus == AnswerGradingStatus.PENDING_MANUAL_REVIEW ||
            answer.gradingStatus == AnswerGradingStatus.MANUALLY_GRADED
    }

    private fun validateFile(file: MultipartFile) {
        if (file.isEmpty) {
            throw ExamValidationException("error.exam.empty_file")
        }
        val filename = file.originalFilename.orEmpty().lowercase()
        if (!filename.endsWith(".xlsx")) {
            throw ExamValidationException("error.exam.invalid_excel_file")
        }
        if (file.size > MAX_FILE_SIZE_BYTES) {
            throw ExamValidationException("error.exam.file_too_large")
        }
    }

    private fun readCellText(row: Row, cellIndex: Int, formatter: DataFormatter): String {
        val cell: Cell = row.getCell(cellIndex) ?: return ""
        return if (cell.cellType == CellType.NUMERIC) {
            BigDecimal.valueOf(cell.numericCellValue).stripTrailingZeros().toPlainString()
        } else {
            formatter.formatCellValue(cell)
        }
    }

    private fun parsePositiveLong(raw: String): Long? {
        if (raw.isBlank()) return null
        val normalized = normalizeArabicDigits(raw)
        val parsed = normalized.toBigDecimalOrNull() ?: return null
        if (parsed.stripTrailingZeros().scale() > 0) return null
        val longValue = runCatching { parsed.longValueExact() }.getOrNull() ?: return null
        return longValue.takeIf { it > 0L }
    }

    private fun parseScore(raw: String): BigDecimal? {
        val normalized = normalizeArabicDigits(raw).replace(",", ".")
        val parsed = normalized.toBigDecimalOrNull() ?: return null
        if (parsed.stripTrailingZeros().scale() > 2) return null
        return parsed.setScale(2, RoundingMode.HALF_UP)
    }

    private fun normalizeArabicDigits(input: String): String {
        val builder = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '\u0660'..'\u0669' -> builder.append(('0'.code + (ch.code - '\u0660'.code)).toChar())
                in '\u06F0'..'\u06F9' -> builder.append(('0'.code + (ch.code - '\u06F0'.code)).toChar())
                '\u066B' -> builder.append('.')
                else -> builder.append(ch)
            }
        }
        return builder.toString()
    }

    private fun formatTopicAndLesson(item: ManualGradingExportRowProjection): String {
        val topic = item.getTopicName().orEmpty()
        val lessonNumber = item.getLessonNumber()
        val lessonTitle = item.getLessonTitle()
        val lessonPart = when {
            lessonNumber != null && !lessonTitle.isNullOrBlank() -> "درس $lessonNumber: $lessonTitle"
            lessonNumber != null -> "درس $lessonNumber"
            !lessonTitle.isNullOrBlank() -> lessonTitle
            else -> ""
        }
        return listOf(topic, lessonPart).filter { it.isNotBlank() }.joinToString(" - ")
    }

    private fun formatQuestionType(type: QuestionType): String {
        return when (type) {
            QuestionType.ESSAY -> "مقالي (Essay)"
            QuestionType.SHORT_ANSWER -> "إجابة قصيرة (Short Answer)"
            QuestionType.FILE_UPLOAD -> "رفع ملف (File Upload)"
            QuestionType.AUDIO_RECORDING -> "تسجيل صوتي (Audio)"
            else -> type.name
        }
    }

    private fun formatGradingStatus(status: AnswerGradingStatus): String {
        return when (status) {
            AnswerGradingStatus.PENDING_MANUAL_REVIEW -> "بانتظار التصحيح (Pending)"
            AnswerGradingStatus.MANUALLY_GRADED -> "تم التصحيح (Graded)"
            AnswerGradingStatus.AUTO_GRADED -> "تلقائي (Auto)"
        }
    }

    private fun formatStudentAnswer(item: ManualGradingExportRowProjection): String {
        val parts = mutableListOf<String>()
        val text = item.getAnswerText()?.trim()
        if (!text.isNullOrEmpty()) {
            parts.add(text)
        }
        val fileUrl = item.getFileUrl()?.trim()
        if (!fileUrl.isNullOrEmpty()) {
            val fileLabel = buildString {
                val fileName = item.getFileName()?.trim()
                if (!fileName.isNullOrEmpty()) {
                    append(fileName)
                    append(" - ")
                }
                item.getAudioDurationSeconds()?.let { seconds ->
                    append("(${seconds}s) ")
                }
                append(fileUrl)
            }
            parts.add(fileLabel)
        }
        return parts.joinToString("\n")
    }

    private fun formatAnswerPreview(answer: ExamAnswer): String? {
        val text = answer.answerText?.trim()
        if (!text.isNullOrEmpty()) {
            return text.take(PREVIEW_TEXT_LIMIT)
        }
        val fileName = answer.fileName?.trim()
        if (!fileName.isNullOrEmpty()) {
            return fileName.take(PREVIEW_TEXT_LIMIT)
        }
        return answer.fileUrl?.trim()?.take(PREVIEW_TEXT_LIMIT)
    }

    private fun formatDecimal(value: BigDecimal): String {
        return value.stripTrailingZeros().toPlainString()
    }

    companion object {
        private const val SHEET_NAME = "Manual Grading"
        private const val INSTRUCTIONS_SHEET_NAME = "Instructions"
        private const val ANSWER_ID_COLUMN_INDEX = 0
        private const val SCORE_COLUMN_INDEX = 12
        private const val MAX_FILE_SIZE_BYTES = 5L * 1024L * 1024L
        private const val MAX_IMPORT_ROWS = 5000
        private const val MAX_EXPORT_ROWS = 50000
        private const val PAGE_CHUNK_SIZE = 500
        private const val PREVIEW_TEXT_LIMIT = 140
    }
}
