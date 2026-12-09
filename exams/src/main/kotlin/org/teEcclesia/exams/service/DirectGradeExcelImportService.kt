package org.teEcclesia.exams.service

import org.apache.poi.ss.usermodel.Cell
import org.apache.poi.ss.usermodel.CellType
import org.apache.poi.ss.usermodel.DataFormatter
import org.apache.poi.ss.usermodel.FillPatternType
import org.apache.poi.ss.usermodel.IndexedColors
import org.apache.poi.ss.usermodel.Row
import org.apache.poi.ss.usermodel.WorkbookFactory
import org.apache.poi.ss.util.CellRangeAddressList
import org.apache.poi.xssf.usermodel.XSSFDataValidationHelper
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.multipart.MultipartFile
import org.teEcclesia.exams.api.dto.response.DirectGradeImportPreviewResponse
import org.teEcclesia.exams.api.dto.response.ParsedDirectGradeImportItemResponse
import org.teEcclesia.exams.entity.enums.AttemptEntrySource
import org.teEcclesia.exams.entity.enums.ExamAttemptStatus
import org.teEcclesia.exams.entity.enums.ExamType
import org.teEcclesia.exams.entity.enums.SubmissionGradingStatus
import org.teEcclesia.exams.exception.ExamNotFoundException
import org.teEcclesia.exams.exception.ExamValidationException
import org.teEcclesia.exams.repository.ExamAttemptRepository
import org.teEcclesia.exams.repository.ExamRepository
import org.teEcclesia.i18n.I18nService
import org.teEcclesia.identity.entity.enums.UserStatus
import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.math.RoundingMode

@Service
class DirectGradeExcelImportService(
    private val examRepository: ExamRepository,
    private val examAttemptRepository: ExamAttemptRepository,
    private val i18nService: I18nService
) {

    @Transactional(readOnly = true)
    fun generateImportTemplate(examId: Long): ByteArray {
        val exam = examRepository.findDetailedById(examId) ?: throw ExamNotFoundException()
        val targetYearIds = exam.targetYears.map { it.id }

        XSSFWorkbook().use { workbook ->
            val gradesSheet = workbook.createSheet("Grades")
            gradesSheet.isRightToLeft = true

            val headerStyle = workbook.createCellStyle().apply {
                fillForegroundColor = IndexedColors.GREY_25_PERCENT.index
                fillPattern = FillPatternType.SOLID_FOREGROUND
                setFont(workbook.createFont().apply { bold = true })
            }

            val headers = listOf("student_code", "student_name", "deacons_year", "score", "absent", "notes")
            val headerRow = gradesSheet.createRow(0)
            headers.forEachIndexed { index, title ->
                val cell = headerRow.createCell(index)
                cell.setCellValue(title)
                cell.cellStyle = headerStyle
            }

            var rowIndex = 1
            if (targetYearIds.isNotEmpty()) {
                var pageNumber = 0
                do {
                    val page = examAttemptRepository.findGradebookRows(
                        examId = examId,
                        levelId = exam.level.id,
                        targetYearIds = targetYearIds,
                        approvedStatus = UserStatus.APPROVED,
                        yearIdFilter = -1L,
                        searchPattern = "",
                        statusMode = 0,
                        sortMode = 0,
                        onlineSource = AttemptEntrySource.ONLINE_SUBMISSION,
                        directSource = AttemptEntrySource.DIRECT_GRADE,
                        submittedStatus = ExamAttemptStatus.SUBMITTED,
                        inProgressStatus = ExamAttemptStatus.IN_PROGRESS,
                        pendingStatus = SubmissionGradingStatus.PENDING_MANUAL_REVIEW,
                        gradedStatuses = listOf(SubmissionGradingStatus.AUTO_GRADED, SubmissionGradingStatus.FULLY_GRADED),
                        pageable = PageRequest.of(pageNumber, PAGE_CHUNK_SIZE)
                    )
                    for (student in page.content) {
                        val row = gradesSheet.createRow(rowIndex++)
                        row.createCell(0).setCellValue(student.getStudentCode().orEmpty())
                        row.createCell(1).setCellValue(student.getStudentName())
                        row.createCell(2).setCellValue(student.getDeaconsYearName().orEmpty())
                        if (student.getEntrySource() == AttemptEntrySource.DIRECT_GRADE) {
                            if (student.getAbsentMarkedAt() != null) {
                                row.createCell(4).setCellValue("TRUE")
                            } else if (student.getTotalScore() != null) {
                                row.createCell(3).setCellValue(student.getTotalScore()!!.toDouble())
                            }
                            if (!student.getGraderNotes().isNullOrBlank()) {
                                row.createCell(5).setCellValue(student.getGraderNotes())
                            }
                        }
                    }
                    pageNumber++
                } while (page.hasNext())
            }

            val validationHelper = XSSFDataValidationHelper(gradesSheet)
            val absentConstraint = validationHelper.createExplicitListConstraint(arrayOf("TRUE", "FALSE"))
            val lastValidationRow = maxOf(rowIndex + 50, 200)
            val absentValidation = validationHelper.createValidation(
                absentConstraint,
                CellRangeAddressList(1, lastValidationRow, 4, 4)
            )
            absentValidation.showErrorBox = true
            gradesSheet.addValidationData(absentValidation)

            gradesSheet.setColumnWidth(0, 18 * 256)
            gradesSheet.setColumnWidth(1, 30 * 256)
            gradesSheet.setColumnWidth(2, 20 * 256)
            gradesSheet.setColumnWidth(3, 14 * 256)
            gradesSheet.setColumnWidth(4, 14 * 256)
            gradesSheet.setColumnWidth(5, 35 * 256)

            val instructionsSheet = workbook.createSheet("Instructions")
            instructionsSheet.isRightToLeft = true
            val instructions = listOf(
                "Exam: ${exam.title} (Max Score: ${exam.totalScore.stripTrailingZeros().toPlainString()})",
                "1. student_code: Required student code (e.g. A12345678).",
                "2. student_name & deacons_year: Informational only.",
                "3. score: Numeric score from 0 to ${exam.totalScore.stripTrailingZeros().toPlainString()} (max 2 decimal places).",
                "4. absent: TRUE or FALSE (also accepts نعم / لا). Leave score blank if TRUE.",
                "5. notes: Optional grader notes.",
                "6. Untouched rows where score, absent, and notes are all blank will be skipped automatically.",
                "تعليمات: اترك صفوف الطلاب الذين لم يتم رصد درجاتهم فارغة وسيتم تجاهلها تلقائياً عند الرفع."
            )
            instructions.forEachIndexed { idx, line ->
                instructionsSheet.createRow(idx).createCell(0).setCellValue(line)
            }
            instructionsSheet.setColumnWidth(0, 80 * 256)

            val output = ByteArrayOutputStream()
            workbook.write(output)
            return output.toByteArray()
        }
    }

    @Transactional(readOnly = true)
    fun previewImport(examId: Long, file: MultipartFile): DirectGradeImportPreviewResponse {
        val exam = examRepository.findDetailedById(examId) ?: throw ExamNotFoundException()
        validateFile(file)

        val formatter = DataFormatter()
        val parsedRows = mutableListOf<ParsedDirectGradeRow>()
        var skippedEmptyRowsCount = 0

        file.inputStream.use { inputStream ->
            WorkbookFactory.create(inputStream).use { workbook ->
                val sheet = workbook.getSheet("Grades") ?: workbook.getSheetAt(0)
                val lastRowNum = sheet.lastRowNum
                for (r in 1..lastRowNum) {
                    val row = sheet.getRow(r) ?: continue
                    val studentCode = readCellText(row, 0, formatter).trim()
                    val rawScore = readCellText(row, 3, formatter).trim()
                    val rawAbsent = readCellText(row, 4, formatter).trim()
                    val rawNotes = readCellText(row, 5, formatter).trim()

                    if (studentCode.isBlank() && rawScore.isBlank() && rawAbsent.isBlank() && rawNotes.isBlank()) {
                        continue
                    }
                    if (rawScore.isBlank() && rawAbsent.isBlank() && rawNotes.isBlank()) {
                        skippedEmptyRowsCount++
                        continue
                    }

                    parsedRows.add(
                        ParsedDirectGradeRow(
                            rowNumber = r + 1,
                            studentCode = studentCode,
                            rawScore = rawScore,
                            rawAbsent = rawAbsent,
                            rawNotes = rawNotes
                        )
                    )
                    if (parsedRows.size > MAX_IMPORT_ROWS) {
                        throw ExamValidationException("error.exam.excel_row_limit_exceeded")
                    }
                }
            }
        }

        val distinctCodes = parsedRows.map { it.studentCode }.filter { it.isNotBlank() }.distinct()
        val usersByCode = if (distinctCodes.isEmpty()) {
            emptyMap()
        } else {
            examAttemptRepository.findDirectGradeImportUsersByCodes(distinctCodes)
                .associateBy { it.getCode().orEmpty().trim() }
        }

        val matchedUserIds = usersByCode.values.map { it.getId() }
        val existingAttemptsByUserId = if (matchedUserIds.isEmpty()) {
            emptyMap()
        } else {
            examAttemptRepository.findByExamIdAndUserIdInAndArchivedAtIsNull(examId, matchedUserIds)
                .associateBy { it.user.id }
        }

        val targetYearIds = exam.targetYears.map { it.id }.toSet()
        val seenCodes = mutableSetOf<String>()
        val items = mutableListOf<ParsedDirectGradeImportItemResponse>()

        for (parsed in parsedRows) {
            val errors = mutableListOf<String>()
            val warnings = mutableListOf<String>()

            val user = if (parsed.studentCode.isBlank()) {
                errors.add(i18nService.getMessage("error.exam.import_student_code_required"))
                null
            } else {
                if (!seenCodes.add(parsed.studentCode)) {
                    errors.add(i18nService.getMessage("error.exam.import_duplicate_student_code"))
                }
                val found = usersByCode[parsed.studentCode]
                if (found == null) {
                    errors.add(i18nService.getMessage("error.exam.import_student_not_found"))
                } else if (found.getDeleted() || found.getStatus() != UserStatus.APPROVED) {
                    errors.add(i18nService.getMessage("error.exam.import_student_not_active"))
                }
                found
            }

            val parsedAbsent = parseAbsentFlag(parsed.rawAbsent)
            val absent = if (parsedAbsent == null) {
                errors.add(i18nService.getMessage("error.exam.import_invalid_absent_flag"))
                false
            } else {
                parsedAbsent
            }

            val parsedScore: BigDecimal? = if (absent) {
                null
            } else if (parsed.rawScore.isBlank()) {
                errors.add(i18nService.getMessage("error.exam.direct_grade_score_required"))
                null
            } else {
                val numeric = parsed.rawScore.toBigDecimalOrNull()
                if (numeric == null) {
                    errors.add(i18nService.getMessage("error.exam.import_invalid_score_format"))
                    null
                } else if (numeric < BigDecimal.ZERO || numeric > exam.totalScore) {
                    errors.add(i18nService.getMessage("error.exam.invalid_score_range"))
                    null
                } else if (numeric.stripTrailingZeros().scale() > 2) {
                    errors.add(i18nService.getMessage("error.exam.invalid_score_scale"))
                    null
                } else {
                    numeric.setScale(2, RoundingMode.HALF_UP)
                }
            }

            val existingAttempt = user?.let { existingAttemptsByUserId[it.getId()] }
            if (existingAttempt != null) {
                if (exam.examType == ExamType.ONLINE && existingAttempt.entrySource == AttemptEntrySource.ONLINE_SUBMISSION) {
                    errors.add(i18nService.getMessage("error.exam.student_already_submitted_online"))
                } else if (existingAttempt.entrySource == AttemptEntrySource.DIRECT_GRADE) {
                    warnings.add(i18nService.getMessage("warning.exam.import_will_overwrite_grade"))
                }
            }

            if (user != null) {
                val userLevelId = user.getDeaconsSchoolLevelId()
                val userYearId = user.getDeaconsSchoolYearId()
                if (userLevelId != exam.level.id || userYearId == null || userYearId !in targetYearIds) {
                    warnings.add(i18nService.getMessage("warning.exam.import_student_outside_target"))
                }
            }

            items.add(
                ParsedDirectGradeImportItemResponse(
                    rowNumber = parsed.rowNumber,
                    studentId = user?.getId(),
                    studentCode = parsed.studentCode,
                    studentName = user?.getDisplayName(),
                    deaconsYearName = user?.getDeaconsSchoolYearName(),
                    score = parsedScore,
                    absent = absent,
                    notes = parsed.rawNotes.ifEmpty { null },
                    existingScore = existingAttempt?.totalScore,
                    existingAbsent = existingAttempt?.absentMarkedAt != null,
                    valid = errors.isEmpty(),
                    errors = errors,
                    warnings = warnings
                )
            )
        }

        val validCount = items.count { it.valid }
        return DirectGradeImportPreviewResponse(
            examId = examId,
            maxScore = exam.totalScore,
            totalRows = items.size,
            validCount = validCount,
            invalidCount = items.size - validCount,
            skippedEmptyRowsCount = skippedEmptyRowsCount,
            items = items
        )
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

    private fun parseAbsentFlag(raw: String): Boolean? {
        if (raw.isBlank()) return false
        return when (raw.trim().lowercase()) {
            "true", "1", "yes", "نعم" -> true
            "false", "0", "no", "لا" -> false
            else -> null
        }
    }

    companion object {
        private const val MAX_FILE_SIZE_BYTES = 5L * 1024L * 1024L
        private const val MAX_IMPORT_ROWS = 2000
        private const val PAGE_CHUNK_SIZE = 500
    }
}
