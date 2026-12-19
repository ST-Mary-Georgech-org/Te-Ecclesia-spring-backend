package org.teEcclesia.exams.service

import org.apache.poi.ss.usermodel.CellStyle
import org.apache.poi.ss.usermodel.FillPatternType
import org.apache.poi.ss.usermodel.IndexedColors
import org.apache.poi.ss.util.CellRangeAddress
import org.apache.poi.xssf.streaming.SXSSFSheet
import org.apache.poi.xssf.streaming.SXSSFWorkbook
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.teEcclesia.exams.api.dto.response.ExamInsightsResponse
import org.teEcclesia.exams.entity.enums.AttemptEntrySource
import org.teEcclesia.exams.entity.enums.ExamType
import org.teEcclesia.exams.entity.enums.GradebookSortOption
import org.teEcclesia.exams.entity.enums.GradebookStudentStatus
import org.teEcclesia.exams.entity.enums.SubmissionGradingStatus
import org.teEcclesia.exams.exception.ExamNotFoundException
import org.teEcclesia.exams.repository.ExamAttemptRepository
import org.teEcclesia.exams.repository.ExamRepository
import org.teEcclesia.exams.repository.projection.AdminExamSummaryProjection
import org.teEcclesia.exams.util.ExamDurationFormatter
import org.teEcclesia.identity.entity.enums.UserStatus
import org.teEcclesia.identity.exception.ResourceNotFoundException
import org.teEcclesia.identity.repository.DeaconsSchoolLevelRepository
import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Service
class ExamExcelExportService(
    private val examInsightsService: ExamInsightsService,
    private val examRepository: ExamRepository,
    private val examAttemptRepository: ExamAttemptRepository,
    private val levelRepository: DeaconsSchoolLevelRepository
) {

    @Transactional(readOnly = true)
    fun exportExamExcel(examId: Long): ByteArray {
        val exam = examRepository.findById(examId).orElseThrow { ExamNotFoundException() }
        val isOnlineExam = exam.examType == ExamType.ONLINE
        val hasResourceUrl = exam.resourceUrl != null
        val insights = examInsightsService.getExamInsights(examId)
        val workbook = SXSSFWorkbook(100)
        try {
            val headerStyle = createHeaderStyle(workbook)
            val passStyle = createStatusStyle(workbook, IndexedColors.LIGHT_GREEN)
            val failStyle = createStatusStyle(workbook, IndexedColors.ROSE)
            val absentStyle = createStatusStyle(workbook, IndexedColors.GREY_25_PERCENT)
            val pendingStyle = createStatusStyle(workbook, IndexedColors.LIGHT_YELLOW)

            val insightsSheet = workbook.createSheet("Insights")
            insightsSheet.isRightToLeft = true
            writeInsightsSheet(insightsSheet, headerStyle, insights)

            val gradebookSheet = workbook.createSheet("Gradebook")
            gradebookSheet.isRightToLeft = true
            gradebookSheet.createFreezePane(0, 1)

            val coreHeaders = listOf(
                "#",
                "الكود (Code)",
                "الاسم (Student Name)",
                "السنة (Year)",
                "طريقة الرصد (Source)",
                "الحالة (Status)",
                "الدرجة (Score)",
                "الدرجة العظمى (Max)",
                "النسبة %",
                "النتيجة (Pass/Fail)"
            )
            val timingAndGradingHeaders = if (isOnlineExam) {
                listOf(
                    "وقت فتح الامتحان (Started At)",
                    "وقت التسليم (Submitted At)",
                    "الوقت المنقضي (Duration)",
                    "تاريخ التصحيح/الرصد (Graded At)",
                    "المصحح (Grader)",
                    "ملاحظات (Notes)"
                )
            } else {
                listOf(
                    "تاريخ التسليم/الرصد",
                    "المصحح (Grader)",
                    "ملاحظات (Notes)"
                )
            }
            val headers = buildList {
                addAll(coreHeaders)
                addAll(timingAndGradingHeaders)
                if (hasResourceUrl) {
                    add("فتح الرابط (Link Opened)")
                    add("نسخ الرابط (Link Copied)")
                }
            }
            val headerRow = gradebookSheet.createRow(0)
            headers.forEachIndexed { col, title ->
                val cell = headerRow.createCell(col)
                cell.setCellValue(title)
                cell.cellStyle = headerStyle
            }

            var rowIndex = 1
            var pageNumber = 0
            do {
                val page = examInsightsService.getExamGradebook(
                    examId = examId,
                    status = null,
                    yearId = null,
                    search = null,
                    sort = GradebookSortOption.NAME_ASC,
                    pageable = PageRequest.of(pageNumber, PAGE_CHUNK_SIZE)
                )
                for (student in page.content) {
                    if (rowIndex > MAX_EXPORT_ROWS) {
                        break
                    }
                    val row = gradebookSheet.createRow(rowIndex)
                    row.createCell(0).setCellValue(rowIndex.toDouble())
                    row.createCell(1).setCellValue(student.studentCode.orEmpty())
                    row.createCell(2).setCellValue(student.studentName)
                    row.createCell(3).setCellValue(student.deaconsYearName.orEmpty())
                    row.createCell(4).setCellValue(student.entrySource?.name.orEmpty())

                    val statusCell = row.createCell(5)
                    statusCell.setCellValue(student.status.name)
                    when (student.status) {
                        GradebookStudentStatus.ABSENT -> statusCell.cellStyle = absentStyle
                        GradebookStudentStatus.PENDING_MANUAL_REVIEW -> statusCell.cellStyle = pendingStyle
                        else -> Unit
                    }

                    if (student.score != null) {
                        row.createCell(6).setCellValue(student.score.toDouble())
                    }
                    row.createCell(7).setCellValue(student.maxScore.toDouble())
                    if (student.percentage != null) {
                        row.createCell(8).setCellValue(student.percentage.toDouble())
                    }

                    val resultCell = row.createCell(9)
                    when (student.passed) {
                        true -> {
                            resultCell.setCellValue("ناجح (PASS)")
                            resultCell.cellStyle = passStyle
                        }
                        false -> {
                            resultCell.setCellValue("راسب (FAIL)")
                            resultCell.cellStyle = failStyle
                        }
                        null -> resultCell.setCellValue("")
                    }

                    var col = 10
                    if (isOnlineExam) {
                        val isOnlineRow = student.entrySource == AttemptEntrySource.ONLINE_SUBMISSION
                        row.createCell(col++).setCellValue(
                            if (isOnlineRow) student.startedAt?.let(DATE_TIME_FORMATTER::format).orEmpty() else ""
                        )
                        row.createCell(col++).setCellValue(
                            if (isOnlineRow) student.submittedAt?.let(DATE_TIME_FORMATTER::format).orEmpty() else ""
                        )
                        row.createCell(col++).setCellValue(
                            if (isOnlineRow) {
                                ExamDurationFormatter.formatElapsedDuration(student.startedAt, student.submittedAt)
                            } else {
                                ""
                            }
                        )
                        row.createCell(col++).setCellValue(
                            student.gradedAt?.let(DATE_TIME_FORMATTER::format).orEmpty()
                        )
                    } else {
                        val timestamp = student.gradedAt ?: student.submittedAt
                        row.createCell(col++).setCellValue(
                            timestamp?.let(DATE_TIME_FORMATTER::format).orEmpty()
                        )
                    }
                    row.createCell(col++).setCellValue(student.gradedByName.orEmpty())
                    row.createCell(col++).setCellValue(student.graderNotes.orEmpty())
                    if (hasResourceUrl) {
                        row.createCell(col++).setCellValue(
                            student.resourceLinkOpenedAt?.let { "✓ (${DATE_TIME_FORMATTER.format(it)})" }.orEmpty()
                        )
                        row.createCell(col).setCellValue(
                            student.resourceLinkCopiedAt?.let { "✓ (${DATE_TIME_FORMATTER.format(it)})" }.orEmpty()
                        )
                    }
                    rowIndex++
                }
                pageNumber++
            } while (page.hasNext() && rowIndex <= MAX_EXPORT_ROWS)

            if (rowIndex > 1) {
                gradebookSheet.setAutoFilter(CellRangeAddress(0, rowIndex - 1, 0, headers.size - 1))
            }
            setGradebookColumnWidths(gradebookSheet, isOnlineExam, hasResourceUrl)

            val output = ByteArrayOutputStream()
            workbook.write(output)
            return output.toByteArray()
        } finally {
            workbook.dispose()
            workbook.close()
        }
    }

    @Transactional(readOnly = true)
    fun exportLevelExcel(levelId: Long, yearId: Long?): ByteArray {
        val level = levelRepository.findById(levelId).orElseThrow {
            ResourceNotFoundException("error.deacons_level_not_found")
        }

        val exams = mutableListOf<AdminExamSummaryProjection>()
        var examPageNum = 0
        do {
            val examPage = examRepository.findSummariesByLevelId(levelId, PageRequest.of(examPageNum, 200))
            exams.addAll(examPage.content)
            examPageNum++
        } while (examPage.hasNext())

        val workbook = SXSSFWorkbook(100)
        try {
            val headerStyle = createHeaderStyle(workbook)

            val summarySheet = workbook.createSheet("Level Summary")
            summarySheet.isRightToLeft = true
            summarySheet.createFreezePane(0, 1)

            val summaryTitleRow = summarySheet.createRow(0)
            summaryTitleRow.createCell(0).setCellValue("المستوى (Level)")
            summaryTitleRow.createCell(1).setCellValue(level.name)

            val summaryHeaders = listOf(
                "الامتحان (Exam)",
                "النوع (Type)",
                "الدرجة العظمى (Max)",
                "درجة النجاح (Passing)",
                "عدد المصححين (Graded)",
                "المتوسط (Average)",
                "نسبة النجاح % (Pass Rate)"
            )
            val summaryHeaderRow = summarySheet.createRow(2)
            summaryHeaders.forEachIndexed { idx, title ->
                val cell = summaryHeaderRow.createCell(idx)
                cell.setCellValue(title)
                cell.cellStyle = headerStyle
            }

            exams.forEachIndexed { idx, exam ->
                val examInsights = examInsightsService.getExamInsights(exam.getId())
                val row = summarySheet.createRow(3 + idx)
                row.createCell(0).setCellValue(examInsights.examTitle)
                row.createCell(1).setCellValue(examInsights.examType.name)
                row.createCell(2).setCellValue(examInsights.totalScore.toDouble())
                row.createCell(3).setCellValue(examInsights.passingScore.toDouble())
                row.createCell(4).setCellValue(examInsights.gradedCount.toDouble())
                if (examInsights.averageScore != null) {
                    row.createCell(5).setCellValue(examInsights.averageScore.toDouble())
                }
                if (examInsights.passRatePercentage != null) {
                    row.createCell(6).setCellValue(examInsights.passRatePercentage.toDouble())
                }
            }
            for (c in summaryHeaders.indices) {
                summarySheet.setColumnWidth(c, 24 * 256)
            }

            val combinedSheet = workbook.createSheet("Combined Gradebook")
            combinedSheet.isRightToLeft = true
            combinedSheet.createFreezePane(0, 1)

            val combinedHeaderRow = combinedSheet.createRow(0)
            val baseHeaders = listOf("#", "الكود (Code)", "الاسم (Student Name)", "السنة (Year)")
            baseHeaders.forEachIndexed { idx, title ->
                val cell = combinedHeaderRow.createCell(idx)
                cell.setCellValue(title)
                cell.cellStyle = headerStyle
            }
            exams.forEachIndexed { idx, exam ->
                val col = baseHeaders.size + idx
                val cell = combinedHeaderRow.createCell(col)
                cell.setCellValue("${exam.getTitle()} (${exam.getTotalScore().stripTrailingZeros().toPlainString()})")
                cell.cellStyle = headerStyle
            }
            val totalStartCol = baseHeaders.size + exams.size
            val totalHeaders = listOf("المجموع (Total Earned)", "المجموع الكلي (Total Max)", "النسبة الكلية %")
            totalHeaders.forEachIndexed { idx, title ->
                val cell = combinedHeaderRow.createCell(totalStartCol + idx)
                cell.setCellValue(title)
                cell.cellStyle = headerStyle
            }

            val examIds = exams.map { it.getId() }
            var rowIndex = 1
            var studentPageNum = 0
            do {
                val studentPage = examAttemptRepository.findEnrolledStudentsByLevelId(
                    levelId = levelId,
                    approvedStatus = UserStatus.APPROVED,
                    yearIdFilter = yearId ?: -1L,
                    pageable = PageRequest.of(studentPageNum, PAGE_CHUNK_SIZE)
                )
                val studentIds = studentPage.content.map { it.getStudentId() }
                val attemptsByKey = if (examIds.isEmpty() || studentIds.isEmpty()) {
                    emptyMap()
                } else {
                    examAttemptRepository.findActiveAttemptScoresByExamIdsAndStudentIds(examIds, studentIds)
                        .associateBy { it.getStudentId() to it.getExamId() }
                }

                for (student in studentPage.content) {
                    if (rowIndex > MAX_EXPORT_ROWS) {
                        break
                    }
                    val row = combinedSheet.createRow(rowIndex)
                    row.createCell(0).setCellValue(rowIndex.toDouble())
                    row.createCell(1).setCellValue(student.getStudentCode().orEmpty())
                    row.createCell(2).setCellValue(student.getStudentName())
                    row.createCell(3).setCellValue(student.getDeaconsYearName().orEmpty())

                    var earnedSum = BigDecimal.ZERO
                    var maxSum = BigDecimal.ZERO

                    exams.forEachIndexed { examIdx, exam ->
                        val col = baseHeaders.size + examIdx
                        val attempt = attemptsByKey[student.getStudentId() to exam.getId()]
                        val cell = row.createCell(col)
                        if (attempt == null) {
                            cell.setCellValue("-")
                        } else if (attempt.getAbsentMarkedAt() != null) {
                            cell.setCellValue("ABSENT")
                        } else if (
                            attempt.getGradingStatus() == SubmissionGradingStatus.AUTO_GRADED ||
                            attempt.getGradingStatus() == SubmissionGradingStatus.FULLY_GRADED
                        ) {
                            val score = attempt.getTotalScore()
                            if (score != null) {
                                cell.setCellValue(score.toDouble())
                                earnedSum = earnedSum.add(score)
                                maxSum = maxSum.add(attempt.getMaxPossibleScore())
                            }
                        } else {
                            cell.setCellValue("PENDING")
                        }
                    }

                    row.createCell(totalStartCol).setCellValue(earnedSum.toDouble())
                    row.createCell(totalStartCol + 1).setCellValue(maxSum.toDouble())
                    val overallPct = if (maxSum > BigDecimal.ZERO) {
                        earnedSum.multiply(BigDecimal("100")).divide(maxSum, 2, RoundingMode.HALF_UP).toDouble()
                    } else {
                        0.0
                    }
                    row.createCell(totalStartCol + 2).setCellValue(overallPct)
                    rowIndex++
                }
                studentPageNum++
            } while (studentPage.hasNext() && rowIndex <= MAX_EXPORT_ROWS)

            for (c in 0 until (totalStartCol + totalHeaders.size)) {
                combinedSheet.setColumnWidth(c, 22 * 256)
            }

            val output = ByteArrayOutputStream()
            workbook.write(output)
            return output.toByteArray()
        } finally {
            workbook.dispose()
            workbook.close()
        }
    }

    private fun writeInsightsSheet(
        sheet: SXSSFSheet,
        headerStyle: CellStyle,
        insights: ExamInsightsResponse
    ) {
        val summaryPairs = listOf(
            "الامتحان (Exam)" to insights.examTitle,
            "المستوى (Level)" to insights.levelName,
            "النوع (Type)" to insights.examType.name,
            "الدرجة العظمى (Total Score)" to insights.totalScore.toPlainString(),
            "درجة النجاح (Passing Score)" to insights.passingScore.toPlainString(),
            "الطلاب المؤهلون (Eligible)" to insights.eligibleCount.toString(),
            "تسليم إلكتروني (Submitted Online)" to insights.submittedOnlineCount.toString(),
            "رصد مباشر (Direct Graded)" to insights.directGradedCount.toString(),
            "مصحح (Graded)" to insights.gradedCount.toString(),
            "بانتظار التصحيح (Pending Review)" to insights.pendingReviewCount.toString(),
            "قيد الحل (In Progress)" to insights.inProgressCount.toString(),
            "غائب (Absent)" to insights.absentCount.toString(),
            "لم يسلم (Not Submitted)" to insights.notSubmittedCount.toString(),
            "مؤرشف (Archived)" to insights.archivedCount.toString(),
            "المتوسط (Average)" to (insights.averageScore?.toPlainString() ?: "-"),
            "متوسط النسبة % (Average %)" to (insights.averagePercentage?.toPlainString() ?: "-"),
            "الوسيط (Median)" to (insights.medianScore?.toPlainString() ?: "-"),
            "أعلى درجة (Highest)" to (insights.highestScore?.toPlainString() ?: "-"),
            "أقل درجة (Lowest)" to (insights.lowestScore?.toPlainString() ?: "-"),
            "ناجح (Passed)" to insights.passedCount.toString(),
            "راسب (Failed)" to insights.failedCount.toString(),
            "نسبة النجاح % (Pass Rate)" to (insights.passRatePercentage?.toPlainString() ?: "-")
        )
        summaryPairs.forEachIndexed { idx, (label, value) ->
            val row = sheet.createRow(idx)
            val labelCell = row.createCell(0)
            labelCell.setCellValue(label)
            labelCell.cellStyle = headerStyle
            row.createCell(1).setCellValue(value)
        }

        val distStartRow = summaryPairs.size + 2
        val distHeader = sheet.createRow(distStartRow)
        listOf("النطاق (Range)", "العدد (Count)", "النسبة %").forEachIndexed { idx, title ->
            val cell = distHeader.createCell(idx)
            cell.setCellValue(title)
            cell.cellStyle = headerStyle
        }
        insights.scoreDistribution.forEachIndexed { idx, bucket ->
            val row = sheet.createRow(distStartRow + 1 + idx)
            row.createCell(0).setCellValue(bucket.label)
            row.createCell(1).setCellValue(bucket.count.toDouble())
            row.createCell(2).setCellValue(bucket.percentage.toDouble())
        }

        sheet.setColumnWidth(0, 34 * 256)
        sheet.setColumnWidth(1, 24 * 256)
        sheet.setColumnWidth(2, 16 * 256)
    }

    private fun createHeaderStyle(workbook: SXSSFWorkbook): CellStyle {
        return workbook.createCellStyle().apply {
            fillForegroundColor = IndexedColors.GREY_25_PERCENT.index
            fillPattern = FillPatternType.SOLID_FOREGROUND
            setFont(workbook.createFont().apply { bold = true })
        }
    }

    private fun createStatusStyle(workbook: SXSSFWorkbook, color: IndexedColors): CellStyle {
        return workbook.createCellStyle().apply {
            fillForegroundColor = color.index
            fillPattern = FillPatternType.SOLID_FOREGROUND
        }
    }

    private fun setGradebookColumnWidths(sheet: SXSSFSheet, isOnlineExam: Boolean, hasResourceUrl: Boolean) {
        val coreWidths = listOf(8, 16, 28, 18, 18, 22, 14, 14, 12, 16)
        val timingAndGradingWidths = if (isOnlineExam) {
            listOf(20, 20, 26, 20, 22, 32)
        } else {
            listOf(20, 22, 32)
        }
        val widths = buildList {
            addAll(coreWidths)
            addAll(timingAndGradingWidths)
            if (hasResourceUrl) {
                add(24)
                add(24)
            }
        }
        widths.forEachIndexed { idx, width ->
            sheet.setColumnWidth(idx, width * 256)
        }
    }

    companion object {
        private const val PAGE_CHUNK_SIZE = 500
        private const val MAX_EXPORT_ROWS = 5000
        private val DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
            .withZone(ZoneId.of("Africa/Cairo"))
    }
}
