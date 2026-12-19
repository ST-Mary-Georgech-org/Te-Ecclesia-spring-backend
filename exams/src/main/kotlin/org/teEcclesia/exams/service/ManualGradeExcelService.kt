package org.teEcclesia.exams.service

import org.apache.poi.common.usermodel.HyperlinkType
import org.apache.poi.ss.usermodel.BorderStyle
import org.apache.poi.ss.usermodel.Cell
import org.apache.poi.ss.usermodel.CellStyle
import org.apache.poi.ss.usermodel.CellType
import org.apache.poi.ss.usermodel.CreationHelper
import org.apache.poi.ss.usermodel.DataFormatter
import org.apache.poi.ss.usermodel.FillPatternType
import org.apache.poi.ss.usermodel.Font
import org.apache.poi.ss.usermodel.HorizontalAlignment
import org.apache.poi.ss.usermodel.IndexedColors
import org.apache.poi.ss.usermodel.Row
import org.apache.poi.ss.usermodel.Sheet
import org.apache.poi.ss.usermodel.SheetVisibility
import org.apache.poi.ss.usermodel.VerticalAlignment
import org.apache.poi.ss.usermodel.Workbook
import org.apache.poi.ss.usermodel.WorkbookFactory
import org.apache.poi.ss.util.CellRangeAddress
import org.apache.poi.xssf.streaming.SXSSFSheet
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
import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType
import org.teEcclesia.exams.entity.enums.SubmissionGradingStatus
import org.teEcclesia.exams.exception.ExamNotFoundException
import org.teEcclesia.exams.exception.ExamValidationException
import org.teEcclesia.exams.repository.ExamAnswerRepository
import org.teEcclesia.exams.repository.ExamAnswerSelectionRepository
import org.teEcclesia.exams.repository.ExamAttemptRepository
import org.teEcclesia.exams.repository.ExamGradingLogItemRepository
import org.teEcclesia.exams.repository.ExamGradingLogRepository
import org.teEcclesia.exams.repository.ExamRepository
import org.teEcclesia.exams.repository.projection.AnswerBlankSelectionProjection
import org.teEcclesia.exams.repository.projection.ManualGradingExportRowProjection
import org.teEcclesia.exams.util.ExamDurationFormatter
import org.teEcclesia.i18n.I18nService
import org.teEcclesia.identity.repository.UserRepository
import org.teEcclesia.storage.service.ExamMediaStorageService
import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

@Service
class ManualGradeExcelService(
    private val examRepository: ExamRepository,
    private val examAnswerRepository: ExamAnswerRepository,
    private val examAnswerSelectionRepository: ExamAnswerSelectionRepository,
    private val examAttemptRepository: ExamAttemptRepository,
    private val examGradingLogRepository: ExamGradingLogRepository,
    private val examGradingLogItemRepository: ExamGradingLogItemRepository,
    private val userRepository: UserRepository,
    private val examMediaStorageService: ExamMediaStorageService,
    private val i18nService: I18nService
) {

    @Transactional(readOnly = true)
    fun exportManualGradingSheet(
        examId: Long,
        scope: ManualGradingExportScope,
        hideStudentIdentity: Boolean = true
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
            val creationHelper = workbook.creationHelper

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

            val cardLabelStyle = workbook.createCellStyle().apply {
                fillForegroundColor = IndexedColors.GREY_25_PERCENT.index
                fillPattern = FillPatternType.SOLID_FOREGROUND
                alignment = HorizontalAlignment.RIGHT
                verticalAlignment = VerticalAlignment.CENTER
                wrapText = true
                setFont(
                    workbook.createFont().apply {
                        bold = true
                    }
                )
            }

            val wrapCellStyle = workbook.createCellStyle().apply {
                wrapText = true
                verticalAlignment = VerticalAlignment.TOP
            }

            val linkCellStyle = workbook.createCellStyle().apply {
                wrapText = true
                verticalAlignment = VerticalAlignment.TOP
                setFont(
                    workbook.createFont().apply {
                        underline = Font.U_SINGLE
                        color = IndexedColors.BLUE.index
                    }
                )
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

            val instructionsSheet = workbook.createSheet(INSTRUCTIONS_SHEET_NAME)
            instructionsSheet.isRightToLeft = true
            val instructions = buildList {
                add("الامتحان / Exam: ${exam.title}")
                if (hideStudentIdentity) {
                    add("وضع التصحيح السري مفعّل: تم إخفاء كود الطالب واسمه والسنة الدراسية وأسماء ملفات المرفقات، وستظهر بيانات الطلاب تلقائياً عند إعادة الرفع للمراجعة.")
                }
                add("1. كل سؤال مقالي موجود في صفحة (Tab) مستقلة ببياناته في الأعلى وجدول إجابات الطلاب أسفله. يمكنك الضغط على اسم التاب في الفهرس أدناه للانتقال مباشرة.")
                add("2. لا تقم بتعديل عمود answer_id (العمود الأول) لأنه يُستخدم لربط كل درجة بإجابة الطالب تلقائياً عند إعادة الرفع.")
                add("3. اكتب الدرجة المستحقة في العمود الأخير (الدرجة المستحقة / Earned Score) بحيث تكون بين 0 والدرجة العظمى للسؤال (بحد أقصى رقمين عشريين).")
                add("4. يمكنك ترك خانة الدرجة فارغة لأي صف لم تقم بتصحيحه بعد، وسيتم تجاهله تلقائياً عند الرفع (يمكن التصحيح والرفع على دفعات).")
                add("5. يمكنك الضغط مباشرة على خلايا (صورة السؤال) أو (مرفق الطالب) لفتح الصورة أو الملف أو التسجيل الصوتي في المتصفح.")
                add("6. Each question is in its own tab. Do not edit answer_id. Enter scores in the last column (0 to Max Score, max 2 decimal places). Blank score rows are skipped.")
            }
            instructions.forEachIndexed { index, line ->
                val row = instructionsSheet.createRow(index)
                val cell = row.createCell(0)
                cell.setCellValue(line)
                cell.cellStyle = wrapCellStyle
                instructionsSheet.addMergedRegion(CellRangeAddress(index, index, 0, 5))
            }

            val indexHeaderRowIndex = instructions.size + 1
            val indexHeaderRow = instructionsSheet.createRow(indexHeaderRowIndex)
            indexHeaderRow.heightInPoints = 26f
            val indexHeaders = listOf(
                "التاب (Sheet)",
                "نص السؤال (Question Text)",
                "الموضوع / الدرس (Topic / Lesson)",
                "نوع السؤال (Question Type)",
                "مستوى الصعوبة (Difficulty)",
                "عدد الإجابات (Answers)"
            )
            indexHeaders.forEachIndexed { colIndex, title ->
                val cell = indexHeaderRow.createCell(colIndex)
                cell.setCellValue(title)
                cell.cellStyle = headerStyle
            }
            var instructionsIndexRow = indexHeaderRowIndex + 1

            val tableHeaders = if (hideStudentIdentity) {
                listOf(
                    "answer_id",
                    "وقت فتح الامتحان (Started At)",
                    "وقت التسليم (Submitted At)",
                    "الوقت المنقضي (Duration)",
                    "إجابة الطالب (Student Answer)",
                    "مرفق الطالب (Attachment)",
                    "الدرجة العظمى (Max Score)",
                    "حالة التصحيح (Status)",
                    "ملاحظات المصحح (Feedback)",
                    "الدرجة المستحقة (Earned Score)"
                )
            } else {
                listOf(
                    "answer_id",
                    "كود الطالب (Student Code)",
                    "اسم الطالب (Student Name)",
                    "السنة الدراسية (Year)",
                    "وقت فتح الامتحان (Started At)",
                    "وقت التسليم (Submitted At)",
                    "الوقت المنقضي (Duration)",
                    "إجابة الطالب (Student Answer)",
                    "مرفق الطالب (Attachment)",
                    "الدرجة العظمى (Max Score)",
                    "حالة التصحيح (Status)",
                    "ملاحظات المصحح (Feedback)",
                    "الدرجة المستحقة (Earned Score)"
                )
            }
            val scoreColIndex = tableHeaders.lastIndex
            val feedbackColIndex = scoreColIndex - 1
            val columnWidths = if (hideStudentIdentity) {
                listOf(14, 20, 20, 26, 52, 34, 16, 22, 34, 22)
            } else {
                listOf(14, 16, 26, 18, 20, 20, 26, 52, 34, 16, 22, 34, 22)
            }

            var currentQuestionId: Long? = null
            var currentSheet: SXSSFSheet? = null
            var currentSheetName: String? = null
            var currentQuestionSummaryItem: ManualGradingExportRowProjection? = null
            var currentSheetRowIndex = 0
            var currentQuestionAnswerCount = 0
            var questionTabNumber = 0
            var totalExportedRows = 0

            fun finalizeCurrentQuestionSheet() {
                val sheetToFinalize = currentSheet ?: return
                val sheetNameToLink = currentSheetName ?: return
                val summaryItem = currentQuestionSummaryItem ?: return

                sheetToFinalize.createFreezePane(0, TABLE_HEADER_ROW_INDEX + 1)
                sheetToFinalize.setAutoFilter(
                    CellRangeAddress(
                        TABLE_HEADER_ROW_INDEX,
                        maxOf(currentSheetRowIndex - 1, TABLE_HEADER_ROW_INDEX + 1),
                        0,
                        scoreColIndex
                    )
                )
                columnWidths.forEachIndexed { index, width ->
                    sheetToFinalize.setColumnWidth(index, width * 256)
                }

                val idxRow = instructionsSheet.createRow(instructionsIndexRow++)
                val linkCell = idxRow.createCell(0)
                linkCell.setCellValue(sheetNameToLink)
                val docLink = creationHelper.createHyperlink(HyperlinkType.DOCUMENT)
                docLink.address = "'$sheetNameToLink'!A1"
                linkCell.hyperlink = docLink
                linkCell.cellStyle = linkCellStyle

                val qTextCell = idxRow.createCell(1)
                qTextCell.setCellValue(summaryItem.getQuestionText())
                qTextCell.cellStyle = wrapCellStyle

                idxRow.createCell(2).setCellValue(formatTopicAndLesson(summaryItem))
                idxRow.createCell(3).setCellValue(formatQuestionType(summaryItem.getQuestionType()))
                idxRow.createCell(4).setCellValue(formatDifficulty(summaryItem.getDifficulty()))
                idxRow.createCell(5).setCellValue(currentQuestionAnswerCount.toDouble())
            }

            var pageNumber = 0
            do {
                val pageable = PageRequest.of(pageNumber, PAGE_CHUNK_SIZE)
                val page = if (hideStudentIdentity) {
                    examAnswerRepository.findManualGradingExportRowsAnonymous(
                        examId = examId,
                        submittedStatus = ExamAttemptStatus.SUBMITTED,
                        statuses = statuses,
                        autoGradedStatus = AnswerGradingStatus.AUTO_GRADED,
                        pageable = pageable
                    )
                } else {
                    examAnswerRepository.findManualGradingExportRows(
                        examId = examId,
                        submittedStatus = ExamAttemptStatus.SUBMITTED,
                        statuses = statuses,
                        autoGradedStatus = AnswerGradingStatus.AUTO_GRADED,
                        pageable = pageable
                    )
                }
                val fillBlankAnswerIds = page.content
                    .filter { it.getQuestionType() == QuestionType.FILL_IN_THE_BLANK }
                    .map { it.getAnswerId() }
                val blanksByAnswerId = if (fillBlankAnswerIds.isEmpty()) {
                    emptyMap()
                } else {
                    examAnswerSelectionRepository.findBlankSelectionsByAnswerIdIn(fillBlankAnswerIds)
                        .groupBy { it.getAnswerId() }
                }
                for (item in page.content) {
                    if (totalExportedRows >= MAX_EXPORT_ROWS) break
                    if (item.getQuestionId() != currentQuestionId) {
                        finalizeCurrentQuestionSheet()
                        questionTabNumber++
                        val tabName = "سؤال $questionTabNumber"
                        val newSheet = workbook.createSheet(tabName)
                        newSheet.isRightToLeft = true
                        writeQuestionHeaderCard(
                            sheet = newSheet,
                            item = item,
                            lastColIndex = scoreColIndex,
                            cardLabelStyle = cardLabelStyle,
                            wrapCellStyle = wrapCellStyle,
                            linkCellStyle = linkCellStyle,
                            creationHelper = creationHelper
                        )
                        val headerRow = newSheet.createRow(TABLE_HEADER_ROW_INDEX)
                        headerRow.heightInPoints = 28f
                        tableHeaders.forEachIndexed { index, title ->
                            val cell = headerRow.createCell(index)
                            cell.setCellValue(title)
                            cell.cellStyle = if (index == scoreColIndex) scoreHeaderStyle else headerStyle
                        }
                        currentQuestionId = item.getQuestionId()
                        currentSheet = newSheet
                        currentSheetName = tabName
                        currentQuestionSummaryItem = item
                        currentSheetRowIndex = TABLE_HEADER_ROW_INDEX + 1
                        currentQuestionAnswerCount = 0
                    }

                    val activeSheet = currentSheet ?: continue
                    val row = activeSheet.createRow(currentSheetRowIndex++)
                    currentQuestionAnswerCount++
                    totalExportedRows++

                    var col = 0
                    row.createCell(col++).setCellValue(item.getAnswerId().toDouble())
                    if (!hideStudentIdentity) {
                        row.createCell(col++).setCellValue(item.getStudentCode().orEmpty())
                        row.createCell(col++).setCellValue(item.getStudentName())
                        row.createCell(col++).setCellValue(item.getDeaconsYearName().orEmpty())
                    }
                    row.createCell(col++).setCellValue(DATE_TIME_FORMATTER.format(item.getStartedAt()))
                    row.createCell(col++).setCellValue(
                        item.getSubmittedAt()?.let(DATE_TIME_FORMATTER::format).orEmpty()
                    )
                    row.createCell(col++).setCellValue(
                        ExamDurationFormatter.formatElapsedDuration(item.getStartedAt(), item.getSubmittedAt())
                    )

                    val answerCell = row.createCell(col++)
                    val formattedAnswer = if (item.getQuestionType() == QuestionType.FILL_IN_THE_BLANK) {
                        formatBlankSelections(blanksByAnswerId[item.getAnswerId()].orEmpty())
                    } else {
                        item.getAnswerText()?.trim().orEmpty()
                    }
                    answerCell.setCellValue(formattedAnswer)
                    answerCell.cellStyle = wrapCellStyle

                    val resolvedFileUrl = examMediaStorageService.toPublicUrl(item.getFileUrl())
                    writeHyperlinkCell(
                        cell = row.createCell(col++),
                        url = resolvedFileUrl,
                        label = formatAttachmentLabel(item, resolvedFileUrl, hideStudentIdentity),
                        creationHelper = creationHelper,
                        linkStyle = linkCellStyle
                    )

                    row.createCell(col++).setCellValue(item.getScaledPoints().toDouble())
                    row.createCell(col++).setCellValue(formatGradingStatus(item.getGradingStatus()))

                    val feedbackCell = row.createCell(feedbackColIndex)
                    item.getGraderFeedback()?.takeIf { it.isNotBlank() }?.let { feedbackCell.setCellValue(it) }
                    feedbackCell.cellStyle = wrapCellStyle

                    val scoreCell = row.createCell(scoreColIndex)
                    scoreCell.cellStyle = scoreInputStyle
                    if (item.getGradingStatus() == AnswerGradingStatus.MANUALLY_GRADED) {
                        item.getEarnedPoints()?.let { scoreCell.setCellValue(it.toDouble()) }
                    }
                }
                pageNumber++
            } while (page.hasNext() && totalExportedRows < MAX_EXPORT_ROWS)

            finalizeCurrentQuestionSheet()

            if (questionTabNumber == 0) {
                val emptyRow = instructionsSheet.createRow(instructionsIndexRow)
                emptyRow.createCell(0).setCellValue("لا توجد إجابات متاحة للتصحيح ضمن النطاق المحدد (No manual answers to grade)")
                instructionsSheet.addMergedRegion(CellRangeAddress(instructionsIndexRow, instructionsIndexRow, 0, 5))
            }

            val instructionsColumnWidths = listOf(18, 56, 28, 22, 18, 18)
            instructionsColumnWidths.forEachIndexed { index, width ->
                instructionsSheet.setColumnWidth(index, width * 256)
            }

            val metaSheet = workbook.createSheet(META_SHEET_NAME)
            val metaRow = metaSheet.createRow(0)
            metaRow.createCell(0).setCellValue(META_EXAM_ID_KEY)
            metaRow.createCell(1).setCellValue(examId.toDouble())
            workbook.setSheetVisibility(workbook.getSheetIndex(metaSheet), SheetVisibility.VERY_HIDDEN)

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
                validateWorkbookExamId(workbook, examId, formatter)
                for (sheetIdx in 0 until workbook.numberOfSheets) {
                    val sheet = workbook.getSheetAt(sheetIdx)
                    val sheetName = sheet.sheetName
                    if (sheetName.equals(INSTRUCTIONS_SHEET_NAME, ignoreCase = true) ||
                        sheetName.equals(META_SHEET_NAME, ignoreCase = true)
                    ) {
                        continue
                    }
                    val headerRowIndex = findHeaderRowIndex(sheet, formatter) ?: continue
                    val headerRow = sheet.getRow(headerRowIndex) ?: continue
                    val answerIdColIndex = resolveColumnIndex(
                        headerRow = headerRow,
                        formatter = formatter,
                        matchers = listOf("answer_id"),
                        fallbackIndex = ANSWER_ID_COLUMN_INDEX
                    )
                    val feedbackColIndex = findOptionalColumnIndex(
                        headerRow = headerRow,
                        formatter = formatter,
                        matchers = listOf("feedback", "ملاحظات")
                    )
                    val scoreColIndex = resolveColumnIndex(
                        headerRow = headerRow,
                        formatter = formatter,
                        matchers = listOf("earned score", "الدرجة المستحقة"),
                        fallbackIndex = headerRow.lastCellNum.toInt().minus(1).takeIf { it >= 0 } ?: SCORE_COLUMN_INDEX
                    )
                    val lastRowNum = sheet.lastRowNum
                    for (r in (headerRowIndex + 1)..lastRowNum) {
                        val row = sheet.getRow(r) ?: continue
                        val rawAnswerId = readCellText(row, answerIdColIndex, formatter).trim()
                        val rawScore = readCellText(row, scoreColIndex, formatter).trim()
                        val rawFeedback = feedbackColIndex
                            ?.let { readCellText(row, it, formatter).trim().ifEmpty { null } }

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
                                rawScore = rawScore,
                                feedback = rawFeedback
                            )
                        )
                    }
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
        val fillBlankPreviewIds = answersById.values
            .filter { it.question.questionType == QuestionType.FILL_IN_THE_BLANK }
            .map { it.id }
        val previewBlanksByAnswerId = if (fillBlankPreviewIds.isEmpty()) {
            emptyMap()
        } else {
            examAnswerSelectionRepository.findBlankSelectionsByAnswerIdIn(fillBlankPreviewIds)
                .groupBy { it.getAnswerId() }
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
                val currentFeedback = answer.graderFeedback?.trim()?.ifEmpty { null }
                val scoreUnchanged = answer.gradingStatus == AnswerGradingStatus.MANUALLY_GRADED &&
                    currentEarned != null &&
                    currentEarned.compareTo(normalizedScore) == 0
                val feedbackUnchanged = currentFeedback == parsed.feedback
                if (scoreUnchanged && feedbackUnchanged) {
                    unchangedCount++
                    continue
                }
                if (answer.gradingStatus == AnswerGradingStatus.MANUALLY_GRADED &&
                    currentEarned != null &&
                    !scoreUnchanged
                ) {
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
                    studentName = answer?.attempt?.user?.fullName,
                    questionOrder = answer?.attemptQuestion?.questionOrder,
                    questionType = answer?.question?.questionType,
                    questionText = answer?.question?.questionText?.take(PREVIEW_TEXT_LIMIT),
                    answerPreview = answer?.let { ans ->
                        formatAnswerPreview(ans, previewBlanksByAnswerId[ans.id].orEmpty())
                    },
                    fileUrl = answer?.fileUrl?.let(examMediaStorageService::toPublicUrl),
                    fileName = answer?.fileName,
                    fileMimeType = answer?.fileMimeType,
                    audioDurationSeconds = answer?.audioDurationSeconds,
                    maxPoints = answer?.attemptQuestion?.scaledPoints,
                    currentEarnedPoints = answer?.earnedPoints,
                    newEarnedPoints = normalizedScore,
                    currentFeedback = answer?.graderFeedback,
                    newFeedback = parsed.feedback,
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
            val normalizedFeedback = gradeReq.feedback?.trim()?.ifEmpty { null }
            val existingEarned = existing.earnedPoints
            val existingFeedback = existing.graderFeedback?.trim()?.ifEmpty { null }
            if (existing.gradingStatus == AnswerGradingStatus.MANUALLY_GRADED &&
                existingEarned != null &&
                existingEarned.compareTo(normalizedPoints) == 0 &&
                existingFeedback == normalizedFeedback
            ) {
                skippedUnchangedCount++
                continue
            }

            val updated = existing.copy(
                gradingStatus = AnswerGradingStatus.MANUALLY_GRADED,
                isCorrect = normalizedPoints.compareTo(maxPoints) == 0,
                earnedPoints = normalizedPoints,
                graderFeedback = normalizedFeedback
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

    private fun writeHyperlinkCell(
        cell: Cell,
        url: String?,
        label: String?,
        creationHelper: CreationHelper,
        linkStyle: CellStyle
    ) {
        if (url.isNullOrBlank()) {
            cell.setCellValue("")
            return
        }
        cell.setCellValue(label?.takeIf { it.isNotBlank() } ?: url)
        val hyperlink = creationHelper.createHyperlink(HyperlinkType.URL)
        hyperlink.address = url
        cell.hyperlink = hyperlink
        cell.cellStyle = linkStyle
    }

    private fun resolveColumnIndex(
        headerRow: Row?,
        formatter: DataFormatter,
        matchers: List<String>,
        fallbackIndex: Int
    ): Int {
        return findOptionalColumnIndex(headerRow, formatter, matchers) ?: fallbackIndex
    }

    private fun findOptionalColumnIndex(
        headerRow: Row?,
        formatter: DataFormatter,
        matchers: List<String>
    ): Int? {
        if (headerRow == null) return null
        val lastCell = headerRow.lastCellNum.toInt()
        for (idx in 0 until lastCell) {
            val text = readCellText(headerRow, idx, formatter).trim().lowercase()
            if (matchers.any { text.contains(it) }) {
                return idx
            }
        }
        return null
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
            QuestionType.FILL_IN_THE_BLANK -> "أكمل الفراغ (Fill in the Blank)"
            QuestionType.FILE_UPLOAD -> "رفع ملف (File Upload)"
            QuestionType.AUDIO_RECORDING -> "تسجيل صوتي (Audio)"
            else -> type.name
        }
    }

    private fun formatBlankSelections(selections: List<AnswerBlankSelectionProjection>): String {
        return selections.mapNotNull { sel ->
            val text = sel.getBlankText()?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val index = sel.getBlankIndex()
            if (index != null) "($index) $text" else text
        }.joinToString("\n")
    }

    private fun formatDifficulty(difficulty: QuestionDifficulty): String {
        return when (difficulty) {
            QuestionDifficulty.EASY -> "سهل (Easy)"
            QuestionDifficulty.MEDIUM -> "متوسط (Medium)"
            QuestionDifficulty.HARD -> "صعب (Hard)"
        }
    }

    private fun formatGradingStatus(status: AnswerGradingStatus): String {
        return when (status) {
            AnswerGradingStatus.PENDING_MANUAL_REVIEW -> "بانتظار التصحيح (Pending)"
            AnswerGradingStatus.MANUALLY_GRADED -> "تم التصحيح (Graded)"
            AnswerGradingStatus.AUTO_GRADED -> "تلقائي (Auto)"
        }
    }

    private fun formatAttachmentLabel(
        item: ManualGradingExportRowProjection,
        resolvedUrl: String?,
        hideStudentIdentity: Boolean
    ): String? {
        if (resolvedUrl.isNullOrBlank()) return null
        val fileName = if (hideStudentIdentity) null else item.getFileName()?.trim()
        val duration = item.getAudioDurationSeconds()
        return buildString {
            if (!fileName.isNullOrEmpty()) {
                append(fileName)
            } else {
                append("فتح المرفق")
            }
            if (duration != null) {
                append(" (${duration}s)")
            }
        }
    }

    private fun formatAnswerPreview(
        answer: ExamAnswer,
        blankSelections: List<AnswerBlankSelectionProjection>
    ): String? {
        if (answer.question.questionType == QuestionType.FILL_IN_THE_BLANK) {
            val formatted = formatBlankSelections(blankSelections).replace("\n", " | ")
            if (formatted.isNotEmpty()) {
                return formatted.take(PREVIEW_TEXT_LIMIT)
            }
        }
        val text = answer.answerText?.trim()
        if (!text.isNullOrEmpty()) {
            return text.take(PREVIEW_TEXT_LIMIT)
        }
        val fileName = answer.fileName?.trim()
        if (!fileName.isNullOrEmpty()) {
            return fileName.take(PREVIEW_TEXT_LIMIT)
        }
        return examMediaStorageService.toPublicUrl(answer.fileUrl)?.take(PREVIEW_TEXT_LIMIT)
    }

    private fun writeQuestionHeaderCard(
        sheet: SXSSFSheet,
        item: ManualGradingExportRowProjection,
        lastColIndex: Int,
        cardLabelStyle: CellStyle,
        wrapCellStyle: CellStyle,
        linkCellStyle: CellStyle,
        creationHelper: CreationHelper
    ) {
        val textRow = sheet.createRow(0)
        textRow.heightInPoints = 32f
        textRow.createCell(0).apply {
            setCellValue("نص السؤال (Question Text)")
            cellStyle = cardLabelStyle
        }
        textRow.createCell(1).apply {
            setCellValue(item.getQuestionText())
            cellStyle = wrapCellStyle
        }
        sheet.addMergedRegion(CellRangeAddress(0, 0, 1, lastColIndex))

        val topicRow = sheet.createRow(1)
        topicRow.createCell(0).apply {
            setCellValue("الموضوع / الدرس (Topic / Lesson)")
            cellStyle = cardLabelStyle
        }
        topicRow.createCell(1).apply {
            setCellValue(formatTopicAndLesson(item))
            cellStyle = wrapCellStyle
        }
        sheet.addMergedRegion(CellRangeAddress(1, 1, 1, lastColIndex))

        val metaRow = sheet.createRow(2)
        metaRow.createCell(0).apply {
            setCellValue("نوع السؤال (Question Type)")
            cellStyle = cardLabelStyle
        }
        metaRow.createCell(1).apply {
            setCellValue(formatQuestionType(item.getQuestionType()))
            cellStyle = wrapCellStyle
        }
        sheet.addMergedRegion(CellRangeAddress(2, 2, 1, 3))
        metaRow.createCell(4).apply {
            setCellValue("مستوى الصعوبة (Difficulty)")
            cellStyle = cardLabelStyle
        }
        metaRow.createCell(5).apply {
            setCellValue(formatDifficulty(item.getDifficulty()))
            cellStyle = wrapCellStyle
        }
        sheet.addMergedRegion(CellRangeAddress(2, 2, 5, lastColIndex))

        val hintRow = sheet.createRow(3)
        hintRow.createCell(0).apply {
            setCellValue("تلميح السؤال (Hint)")
            cellStyle = cardLabelStyle
        }
        hintRow.createCell(1).apply {
            setCellValue(item.getQuestionHint().orEmpty())
            cellStyle = wrapCellStyle
        }
        sheet.addMergedRegion(CellRangeAddress(3, 3, 1, lastColIndex))

        val imageRow = sheet.createRow(4)
        imageRow.createCell(0).apply {
            setCellValue("صورة السؤال (Question Image)")
            cellStyle = cardLabelStyle
        }
        val resolvedQuestionImageUrl = examMediaStorageService.toPublicUrl(item.getQuestionImageUrl())
        writeHyperlinkCell(
            cell = imageRow.createCell(1),
            url = resolvedQuestionImageUrl,
            label = resolvedQuestionImageUrl?.let { "عرض صورة السؤال" },
            creationHelper = creationHelper,
            linkStyle = linkCellStyle
        )
        sheet.addMergedRegion(CellRangeAddress(4, 4, 1, lastColIndex))
    }

    private fun findHeaderRowIndex(sheet: Sheet, formatter: DataFormatter): Int? {
        val maxScan = minOf(sheet.lastRowNum, MAX_HEADER_SCAN_ROW)
        for (r in 0..maxScan) {
            val row = sheet.getRow(r) ?: continue
            val lastCell = row.lastCellNum.toInt()
            if (lastCell <= 0) continue
            for (c in 0 until lastCell) {
                val value = readCellText(row, c, formatter).trim().lowercase()
                if (value.contains("answer_id")) {
                    return r
                }
            }
        }
        return null
    }

    private fun validateWorkbookExamId(
        workbook: Workbook,
        expectedExamId: Long,
        formatter: DataFormatter
    ) {
        val metaSheet = workbook.getSheet(META_SHEET_NAME) ?: return
        for (r in 0..metaSheet.lastRowNum) {
            val row = metaSheet.getRow(r) ?: continue
            val key = readCellText(row, 0, formatter).trim()
            if (key.equals(META_EXAM_ID_KEY, ignoreCase = true)) {
                val rawExamId = readCellText(row, 1, formatter).trim()
                val exportedExamId = parsePositiveLong(rawExamId)
                if (exportedExamId != null && exportedExamId != expectedExamId) {
                    throw ExamValidationException("error.exam.manual_grade_wrong_exam")
                }
                return
            }
        }
    }

    private fun formatDecimal(value: BigDecimal): String {
        return value.stripTrailingZeros().toPlainString()
    }

    companion object {
        private const val INSTRUCTIONS_SHEET_NAME = "Instructions"
        private const val META_SHEET_NAME = "_meta"
        private const val META_EXAM_ID_KEY = "exam_id"
        private const val TABLE_HEADER_ROW_INDEX = 6
        private const val MAX_HEADER_SCAN_ROW = 20
        private const val ANSWER_ID_COLUMN_INDEX = 0
        private const val SCORE_COLUMN_INDEX = 12
        private const val MAX_FILE_SIZE_BYTES = 5L * 1024L * 1024L
        private const val MAX_IMPORT_ROWS = 5000
        private const val MAX_EXPORT_ROWS = 50000
        private const val PAGE_CHUNK_SIZE = 500
        private const val PREVIEW_TEXT_LIMIT = 140
        private val DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
            .withZone(ZoneId.of("Africa/Cairo"))
    }
}
