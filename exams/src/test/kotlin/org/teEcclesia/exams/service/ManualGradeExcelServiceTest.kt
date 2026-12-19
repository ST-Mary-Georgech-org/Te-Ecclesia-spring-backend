package org.teEcclesia.exams.service

import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.apache.poi.ss.usermodel.SheetVisibility
import org.apache.poi.ss.usermodel.WorkbookFactory
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.data.domain.PageImpl
import org.springframework.mock.web.MockMultipartFile
import org.teEcclesia.exams.api.dto.request.ConfirmManualGradeImportRequest
import org.teEcclesia.exams.api.dto.request.ManualGradeImportItemRequest
import org.teEcclesia.exams.entity.Exam
import org.teEcclesia.exams.entity.ExamAnswer
import org.teEcclesia.exams.entity.ExamAttempt
import org.teEcclesia.exams.entity.ExamAttemptQuestion
import org.teEcclesia.exams.entity.ExamGradingLog
import org.teEcclesia.exams.entity.ExamGradingLogItem
import org.teEcclesia.exams.entity.QuestionBank
import org.teEcclesia.exams.entity.enums.AnswerGradingStatus
import org.teEcclesia.exams.entity.enums.ExamAttemptStatus
import org.teEcclesia.exams.entity.enums.ExamType
import org.teEcclesia.exams.entity.enums.ManualGradingExportScope
import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType
import org.teEcclesia.exams.entity.enums.SubmissionGradingStatus
import org.teEcclesia.exams.exception.ExamValidationException
import org.teEcclesia.exams.repository.ExamAnswerRepository
import org.teEcclesia.exams.repository.ExamAnswerSelectionRepository
import org.teEcclesia.exams.repository.ExamAttemptRepository
import org.teEcclesia.exams.repository.ExamGradingLogItemRepository
import org.teEcclesia.exams.repository.ExamGradingLogRepository
import org.teEcclesia.exams.repository.ExamRepository
import org.teEcclesia.exams.repository.projection.AnswerBlankSelectionProjection
import org.teEcclesia.exams.repository.projection.ManualGradingExportRowProjection
import org.teEcclesia.i18n.I18nService
import org.teEcclesia.identity.entity.User
import org.teEcclesia.identity.entity.enums.Gender
import org.teEcclesia.identity.entity.enums.UserRole
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolLevel
import org.teEcclesia.identity.repository.UserRepository
import org.teEcclesia.storage.service.ExamMediaStorageService
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.util.Locale
import java.util.UUID

class ManualGradeExcelServiceTest {

    private val examRepository: ExamRepository = mockk()
    private val examAnswerRepository: ExamAnswerRepository = mockk()
    private val examAnswerSelectionRepository: ExamAnswerSelectionRepository = mockk()
    private val examAttemptRepository: ExamAttemptRepository = mockk()
    private val examGradingLogRepository: ExamGradingLogRepository = mockk()
    private val examGradingLogItemRepository: ExamGradingLogItemRepository = mockk()
    private val userRepository: UserRepository = mockk()
    private val examMediaStorageService: ExamMediaStorageService = mockk()
    private val i18nService: I18nService = mockk()

    private val service = ManualGradeExcelService(
        examRepository = examRepository,
        examAnswerRepository = examAnswerRepository,
        examAnswerSelectionRepository = examAnswerSelectionRepository,
        examAttemptRepository = examAttemptRepository,
        examGradingLogRepository = examGradingLogRepository,
        examGradingLogItemRepository = examGradingLogItemRepository,
        userRepository = userRepository,
        examMediaStorageService = examMediaStorageService,
        i18nService = i18nService
    )

    @Test
    fun `export generates rtl multi-sheet workbook with Instructions first and one tab per question`() {
        val exam = createExam(examType = ExamType.ONLINE)
        val row1 = createExportProjection(
            answerId = 101L,
            questionId = 10L,
            studentCode = "A00000001",
            studentName = "Mina George",
            questionText = "Explain the liturgy",
            answerText = "Detailed student essay",
            scaledPoints = BigDecimal("10.00"),
            gradingStatus = AnswerGradingStatus.PENDING_MANUAL_REVIEW,
            earnedPoints = null
        )
        val row2 = createExportProjection(
            answerId = 102L,
            questionId = 20L,
            studentCode = "A00000002",
            studentName = "Bishoy Hanna",
            questionText = "Record hymn",
            answerText = null,
            fileUrl = "exams/1/submissions/hymn.m4a",
            fileName = "hymn.m4a",
            audioDurationSeconds = 45,
            questionType = QuestionType.AUDIO_RECORDING,
            difficulty = QuestionDifficulty.HARD,
            questionHint = "Sing clearly",
            scaledPoints = BigDecimal("5.00"),
            gradingStatus = AnswerGradingStatus.MANUALLY_GRADED,
            earnedPoints = BigDecimal("4.50")
        )

        val row3 = createExportProjection(
            answerId = 103L,
            questionId = 30L,
            studentCode = "A00000003",
            studentName = "Mark Nabil",
            questionText = "Lent starts with {{1}} and ends with {{2}}",
            answerText = null,
            questionType = QuestionType.FILL_IN_THE_BLANK,
            scaledPoints = BigDecimal("2.00"),
            gradingStatus = AnswerGradingStatus.PENDING_MANUAL_REVIEW,
            earnedPoints = null
        )

        every { examRepository.findDetailedById(1L) } returns exam
        every { examMediaStorageService.toPublicUrl(null) } returns null
        every { examMediaStorageService.toPublicUrl("exams/1/submissions/hymn.m4a") } returns "https://cdn.example.com/exams/1/submissions/hymn.m4a"
        every {
            examAnswerRepository.findManualGradingExportRows(
                examId = 1L,
                submittedStatus = ExamAttemptStatus.SUBMITTED,
                statuses = listOf(AnswerGradingStatus.PENDING_MANUAL_REVIEW, AnswerGradingStatus.MANUALLY_GRADED),
                autoGradedStatus = AnswerGradingStatus.AUTO_GRADED,
                pageable = any()
            )
        } returns PageImpl(listOf(row1, row2, row3))
        every { examAnswerSelectionRepository.findBlankSelectionsByAnswerIdIn(listOf(103L)) } returns listOf(
            createBlankSelection(103L, 1, "الاستعداد"),
            createBlankSelection(103L, 2, "القيامة")
        )

        val bytes = service.exportManualGradingSheet(1L, ManualGradingExportScope.ALL, hideStudentIdentity = false)

        WorkbookFactory.create(ByteArrayInputStream(bytes)).use { wb ->
            assertThat(wb.getSheetName(0)).isEqualTo("Instructions")
            val instructionsSheet = wb.getSheetAt(0)
            assertThat(instructionsSheet.isRightToLeft).isTrue()
            val firstIndexLink = instructionsSheet.getRow(9).getCell(0)
            assertThat(firstIndexLink.stringCellValue).isEqualTo("سؤال 1")
            assertThat(firstIndexLink.hyperlink?.address).isEqualTo("'سؤال 1'!A1")
            assertThat(instructionsSheet.getRow(9).getCell(5).numericCellValue).isEqualTo(1.0)

            val q1Sheet = wb.getSheet("سؤال 1")
            assertThat(q1Sheet).isNotNull()
            assertThat(q1Sheet.isRightToLeft).isTrue()
            assertThat(q1Sheet.getRow(0).getCell(1).stringCellValue).isEqualTo("Explain the liturgy")
            assertThat(q1Sheet.getRow(2).getCell(5).stringCellValue).contains("Medium")
            assertThat(q1Sheet.getRow(6).getCell(0).stringCellValue).isEqualTo("answer_id")
            assertThat(q1Sheet.getRow(6).getCell(11).stringCellValue).contains("Feedback")
            assertThat(q1Sheet.getRow(6).getCell(12).stringCellValue).contains("Earned Score")
            assertThat(q1Sheet.getRow(7).getCell(0).numericCellValue).isEqualTo(101.0)
            assertThat(q1Sheet.getRow(7).getCell(6).stringCellValue).isEqualTo("12 دقيقة و 35 ثانية")
            assertThat(q1Sheet.getRow(7).getCell(12).stringCellValue).isEmpty()

            val q2Sheet = wb.getSheet("سؤال 2")
            assertThat(q2Sheet).isNotNull()
            assertThat(q2Sheet.getRow(2).getCell(5).stringCellValue).contains("Hard")
            assertThat(q2Sheet.getRow(3).getCell(1).stringCellValue).isEqualTo("Sing clearly")
            assertThat(q2Sheet.getRow(7).getCell(0).numericCellValue).isEqualTo(102.0)
            val attachmentCell = q2Sheet.getRow(7).getCell(8)
            assertThat(attachmentCell.stringCellValue).isEqualTo("hymn.m4a (45s)")
            assertThat(attachmentCell.hyperlink?.address).isEqualTo("https://cdn.example.com/exams/1/submissions/hymn.m4a")
            assertThat(q2Sheet.getRow(7).getCell(12).numericCellValue).isEqualTo(4.5)

            val q3Sheet = wb.getSheet("سؤال 3")
            assertThat(q3Sheet).isNotNull()
            assertThat(q3Sheet.getRow(2).getCell(1).stringCellValue).isEqualTo("أكمل الفراغ (Fill in the Blank)")
            assertThat(q3Sheet.getRow(7).getCell(7).stringCellValue).isEqualTo("(1) الاستعداد\n(2) القيامة")

            val metaSheet = wb.getSheet("_meta")
            assertThat(metaSheet).isNotNull()
            assertThat(wb.getSheetVisibility(wb.getSheetIndex(metaSheet))).isEqualTo(SheetVisibility.VERY_HIDDEN)
            assertThat(metaSheet.getRow(0).getCell(0).stringCellValue).isEqualTo("exam_id")
            assertThat(metaSheet.getRow(0).getCell(1).numericCellValue).isEqualTo(1.0)
        }
    }

    @Test
    fun `preview reads grades across multiple per-question sheets and skips Instructions`() {
        val exam = createExam(examType = ExamType.ONLINE)
        val student = createUser("A00000001", "Mina George")
        val attempt = createAttempt(exam, student)
        val answer1 = createAnswer(
            id = 101L,
            attempt = attempt,
            order = 1,
            maxPoints = BigDecimal("10.00"),
            status = AnswerGradingStatus.PENDING_MANUAL_REVIEW,
            earned = null
        )
        val answer2 = createAnswer(
            id = 102L,
            attempt = attempt,
            order = 2,
            maxPoints = BigDecimal("5.00"),
            status = AnswerGradingStatus.PENDING_MANUAL_REVIEW,
            earned = null
        )

        val row1 = createExportProjection(
            answerId = 101L,
            questionId = 10L,
            studentCode = "A00000001",
            studentName = "Mina George",
            questionText = "Question 1",
            answerText = "Answer 1",
            scaledPoints = BigDecimal("10.00"),
            gradingStatus = AnswerGradingStatus.PENDING_MANUAL_REVIEW,
            earnedPoints = null
        )
        val row2 = createExportProjection(
            answerId = 102L,
            questionId = 20L,
            studentCode = "A00000001",
            studentName = "Mina George",
            questionText = "Question 2",
            answerText = "Answer 2",
            scaledPoints = BigDecimal("5.00"),
            gradingStatus = AnswerGradingStatus.PENDING_MANUAL_REVIEW,
            earnedPoints = null
        )

        every { examRepository.findDetailedById(1L) } returns exam
        every { examMediaStorageService.toPublicUrl(any()) } returns null
        every {
            examAnswerRepository.findManualGradingExportRows(
                examId = 1L,
                submittedStatus = ExamAttemptStatus.SUBMITTED,
                statuses = listOf(AnswerGradingStatus.PENDING_MANUAL_REVIEW),
                autoGradedStatus = AnswerGradingStatus.AUTO_GRADED,
                pageable = any()
            )
        } returns PageImpl(listOf(row1, row2))
        every { examAnswerRepository.findDetailedByIdInAndAttemptExamId(any(), 1L) } returns listOf(answer1, answer2)

        val exportedBytes = service.exportManualGradingSheet(1L, ManualGradingExportScope.PENDING_ONLY, hideStudentIdentity = false)
        val gradedBytes = WorkbookFactory.create(ByteArrayInputStream(exportedBytes)).use { wb ->
            wb.getSheet("سؤال 1").getRow(7).getCell(11).setCellValue("Good answer")
            wb.getSheet("سؤال 1").getRow(7).getCell(12).setCellValue(9.0)
            wb.getSheet("سؤال 2").getRow(7).getCell(12).setCellValue(4.5)
            ByteArrayOutputStream().apply { wb.write(this) }.toByteArray()
        }

        val file = MockMultipartFile(
            "file",
            "multi-sheet.xlsx",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            gradedBytes
        )

        val preview = service.previewImport(1L, file)

        assertThat(preview.totalRows).isEqualTo(2)
        assertThat(preview.validCount).isEqualTo(2)
        assertThat(preview.invalidCount).isEqualTo(0)
        assertThat(preview.items.map { it.answerId }).containsExactly(101L, 102L).inOrder()
        assertThat(preview.items[0].newEarnedPoints).isEquivalentAccordingToCompareTo(BigDecimal("9.00"))
        assertThat(preview.items[0].newFeedback).isEqualTo("Good answer")
        assertThat(preview.items[1].newEarnedPoints).isEquivalentAccordingToCompareTo(BigDecimal("4.50"))
    }

    @Test
    fun `export with hideStudentIdentity omits student code, name, year, masks filename, and preview restores identity`() {
        val exam = createExam(examType = ExamType.ONLINE)
        val student = createUser("A00000099", "Mina George")
        val attempt = createAttempt(exam, student)
        val answer = createAnswer(
            id = 201L,
            attempt = attempt,
            order = 1,
            maxPoints = BigDecimal("10.00"),
            status = AnswerGradingStatus.PENDING_MANUAL_REVIEW,
            earned = null
        )
        val row = createExportProjection(
            answerId = 201L,
            questionId = 50L,
            studentCode = "A00000099",
            studentName = "Mina George",
            questionText = "Discuss the Creed",
            answerText = "Student essay text",
            fileUrl = "exams/1/submissions/mina_george_hymn.m4a",
            fileName = "mina_george_hymn.m4a",
            audioDurationSeconds = 30,
            scaledPoints = BigDecimal("10.00"),
            gradingStatus = AnswerGradingStatus.PENDING_MANUAL_REVIEW,
            earnedPoints = null
        )

        every { examRepository.findDetailedById(1L) } returns exam
        every { examMediaStorageService.toPublicUrl(null) } returns null
        every { examMediaStorageService.toPublicUrl("exams/1/submissions/mina_george_hymn.m4a") } returns "https://cdn.example.com/exams/1/submissions/mina_george_hymn.m4a"
        every {
            examAnswerRepository.findManualGradingExportRowsAnonymous(
                examId = 1L,
                submittedStatus = ExamAttemptStatus.SUBMITTED,
                statuses = listOf(AnswerGradingStatus.PENDING_MANUAL_REVIEW),
                autoGradedStatus = AnswerGradingStatus.AUTO_GRADED,
                pageable = any()
            )
        } returns PageImpl(listOf(row))
        every { examAnswerRepository.findDetailedByIdInAndAttemptExamId(any(), 1L) } returns listOf(answer)

        val exportedBytes = service.exportManualGradingSheet(
            examId = 1L,
            scope = ManualGradingExportScope.PENDING_ONLY,
            hideStudentIdentity = true
        )

        val gradedBytes = WorkbookFactory.create(ByteArrayInputStream(exportedBytes)).use { wb ->
            val q1 = wb.getSheet("سؤال 1")
            assertThat(q1).isNotNull()
            val headerTexts = (0 until q1.getRow(6).lastCellNum.toInt())
                .map { q1.getRow(6).getCell(it).stringCellValue }
            assertThat(headerTexts).hasSize(10)
            assertThat(headerTexts.none { it.contains("Student Code") || it.contains("Student Name") || it.contains("Year") }).isTrue()
            assertThat(q1.getRow(7).getCell(5).stringCellValue).isEqualTo("فتح المرفق (30s)")

            q1.getRow(7).getCell(8).setCellValue("Great explanation")
            q1.getRow(7).getCell(9).setCellValue(8.5)
            ByteArrayOutputStream().apply { wb.write(this) }.toByteArray()
        }

        val file = MockMultipartFile(
            "file",
            "blind.xlsx",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            gradedBytes
        )

        val preview = service.previewImport(1L, file)

        assertThat(preview.validCount).isEqualTo(1)
        assertThat(preview.items[0].answerId).isEqualTo(201L)
        assertThat(preview.items[0].questionType).isEqualTo(QuestionType.ESSAY)
        assertThat(preview.items[0].studentCode).isEqualTo("A00000099")
        assertThat(preview.items[0].studentName).contains("Mina George")
        assertThat(preview.items[0].newEarnedPoints).isEquivalentAccordingToCompareTo(BigDecimal("8.50"))
        assertThat(preview.items[0].newFeedback).isEqualTo("Great explanation")
    }

    @Test
    fun `preview rejects workbook exported for a different exam`() {
        every { examRepository.findDetailedById(1L) } returns createExam(examType = ExamType.ONLINE)

        val excelBytes = buildImportWorkbook(
            rows = listOf(10L to "9"),
            metaExamId = 99L
        )
        val file = MockMultipartFile(
            "file",
            "wrong-exam.xlsx",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            excelBytes
        )

        val exception = assertThrows<ExamValidationException> {
            service.previewImport(1L, file)
        }
        assertThat(exception.message).isEqualTo("error.exam.manual_grade_wrong_exam")
    }

    @Test
    fun `export rejects non-online exams`() {
        every { examRepository.findDetailedById(1L) } returns createExam(examType = ExamType.DIRECT_GRADE)

        assertThrows<ExamValidationException> {
            service.exportManualGradingSheet(1L, ManualGradingExportScope.PENDING_ONLY)
        }
    }

    @Test
    fun `preview handles valid, blank, unchanged, overwrite, out-of-range, and duplicate rows`() {
        val exam = createExam(examType = ExamType.ONLINE)
        val student = createUser("A00000001", "Mina George")
        val attempt = createAttempt(exam, student)
        val pendingAnswer = createAnswer(
            id = 10L,
            attempt = attempt,
            order = 1,
            maxPoints = BigDecimal("10.00"),
            status = AnswerGradingStatus.PENDING_MANUAL_REVIEW,
            earned = null
        )
        val gradedUnchanged = createAnswer(
            id = 11L,
            attempt = attempt,
            order = 2,
            maxPoints = BigDecimal("10.00"),
            status = AnswerGradingStatus.MANUALLY_GRADED,
            earned = BigDecimal("8.00")
        )
        val gradedOverwrite = createAnswer(
            id = 12L,
            attempt = attempt,
            order = 3,
            maxPoints = BigDecimal("10.00"),
            status = AnswerGradingStatus.MANUALLY_GRADED,
            earned = BigDecimal("6.00")
        )
        val outOfRangeAnswer = createAnswer(
            id = 13L,
            attempt = attempt,
            order = 4,
            maxPoints = BigDecimal("5.00"),
            status = AnswerGradingStatus.PENDING_MANUAL_REVIEW,
            earned = null
        )

        every { examRepository.findDetailedById(1L) } returns exam
        every { examAnswerRepository.findDetailedByIdInAndAttemptExamId(any(), 1L) } returns listOf(
            pendingAnswer,
            gradedUnchanged,
            gradedOverwrite,
            outOfRangeAnswer
        )
        every { i18nService.currentLocale() } returns Locale.ENGLISH
        every { i18nService.getMessage(any(), any(), any(), *anyVararg()) } answers { firstArg() }

        val excelBytes = buildImportWorkbook(
            listOf(
                10L to "9.5",
                11L to "8",
                12L to "7.5",
                13L to "6",
                10L to "8",
                14L to ""
            )
        )
        val file = MockMultipartFile(
            "file",
            "manual.xlsx",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            excelBytes
        )

        val preview = service.previewImport(1L, file)

        assertThat(preview.skippedEmptyRowsCount).isEqualTo(1)
        assertThat(preview.unchangedCount).isEqualTo(1)
        assertThat(preview.validCount).isEqualTo(2)
        assertThat(preview.invalidCount).isEqualTo(2)
        assertThat(preview.overwriteWarningCount).isEqualTo(1)
        assertThat(preview.items).hasSize(4)
        assertThat(preview.items[0].valid).isTrue()
        assertThat(preview.items[1].warnings).containsExactly("warning.exam.manual_grade_overwrite")
        assertThat(preview.items[2].valid).isFalse()
        assertThat(preview.items[2].errors).contains("error.exam.manual_grade_score_out_of_range")
        assertThat(preview.items[3].valid).isFalse()
        assertThat(preview.items[3].errors).contains("error.exam.manual_grade_duplicate_answer_id")
    }

    @Test
    fun `confirm updates answers preserving feedback, recalculates attempt, and writes audit logs`() {
        val adminId = UUID.randomUUID()
        val adminUser = createUser("K00000001", "Admin User", UserRole.ADMIN)
        val exam = createExam(examType = ExamType.ONLINE)
        val student = createUser("A00000001", "Mina George")
        val attempt = createAttempt(exam, student)

        val autoAnswer = createAnswer(
            id = 1L,
            attempt = attempt,
            order = 1,
            maxPoints = BigDecimal("10.00"),
            status = AnswerGradingStatus.AUTO_GRADED,
            earned = BigDecimal("8.00"),
            isAutoGraded = true
        )
        val essayAnswer = createAnswer(
            id = 2L,
            attempt = attempt,
            order = 2,
            maxPoints = BigDecimal("10.00"),
            status = AnswerGradingStatus.PENDING_MANUAL_REVIEW,
            earned = null,
            feedback = "Existing in-app feedback"
        )

        val savedAnswersSlot = slot<List<ExamAnswer>>()
        val savedAttemptsSlot = slot<List<ExamAttempt>>()
        val savedLogItemsSlot = slot<List<ExamGradingLogItem>>()

        every { examRepository.findDetailedById(1L) } returns exam
        every { examAnswerRepository.findDetailedByIdInAndAttemptExamId(listOf(2L), 1L) } returns listOf(essayAnswer)
        every { examAnswerRepository.saveAll(capture(savedAnswersSlot)) } answers { savedAnswersSlot.captured }
        every { examAnswerRepository.findByAttemptIdInOrderByAttemptQuestionQuestionOrderAsc(setOf(attempt.id)) } returns listOf(
            autoAnswer,
            essayAnswer
        )
        every { userRepository.getReferenceById(adminId) } returns adminUser
        every { examAttemptRepository.saveAll(capture(savedAttemptsSlot)) } answers { savedAttemptsSlot.captured }
        every { examGradingLogRepository.saveAll(any<List<ExamGradingLog>>()) } answers { firstArg() }
        every { examGradingLogItemRepository.saveAll(capture(savedLogItemsSlot)) } answers { savedLogItemsSlot.captured }

        val result = service.confirmImport(
            adminId = adminId,
            examId = 1L,
            request = ConfirmManualGradeImportRequest(
                grades = listOf(
                    ManualGradeImportItemRequest(
                        answerId = 2L,
                        earnedPoints = BigDecimal("7.5"),
                        feedback = "Great work"
                    )
                )
            )
        )

        assertThat(result.gradedAnswersCount).isEqualTo(1)
        assertThat(result.updatedAttemptsCount).isEqualTo(1)
        assertThat(result.fullyGradedAttemptsCount).isEqualTo(1)
        assertThat(result.skippedUnchangedCount).isEqualTo(0)

        val savedAnswer = savedAnswersSlot.captured.single()
        assertThat(savedAnswer.gradingStatus).isEqualTo(AnswerGradingStatus.MANUALLY_GRADED)
        assertThat(savedAnswer.earnedPoints).isEqualTo(BigDecimal("7.50"))
        assertThat(savedAnswer.graderFeedback).isEqualTo("Great work")

        val savedAttempt = savedAttemptsSlot.captured.single()
        assertThat(savedAttempt.gradingStatus).isEqualTo(SubmissionGradingStatus.FULLY_GRADED)
        assertThat(savedAttempt.autoGradedScore).isEqualTo(BigDecimal("8.00"))
        assertThat(savedAttempt.manualGradedScore).isEqualTo(BigDecimal("7.50"))
        assertThat(savedAttempt.totalScore).isEqualTo(BigDecimal("15.50"))

        assertThat(savedLogItemsSlot.captured).hasSize(1)
        assertThat(savedLogItemsSlot.captured.single().newPoints).isEqualTo(BigDecimal("7.50"))
        verify(exactly = 1) { examGradingLogRepository.saveAll(any<List<ExamGradingLog>>()) }
    }

    private fun buildImportWorkbook(
        rows: List<Pair<Long, String>>,
        metaExamId: Long? = null
    ): ByteArray {
        XSSFWorkbook().use { wb ->
            val sheet = wb.createSheet("Manual Grading")
            val header = sheet.createRow(0)
            header.createCell(0).setCellValue("answer_id")
            header.createCell(12).setCellValue("الدرجة المستحقة (Earned Score)")
            rows.forEachIndexed { idx, (answerId, score) ->
                val row = sheet.createRow(idx + 1)
                row.createCell(0).setCellValue(answerId.toDouble())
                if (score.isNotEmpty()) {
                    row.createCell(12).setCellValue(score)
                }
            }
            if (metaExamId != null) {
                val metaSheet = wb.createSheet("_meta")
                val metaRow = metaSheet.createRow(0)
                metaRow.createCell(0).setCellValue("exam_id")
                metaRow.createCell(1).setCellValue(metaExamId.toDouble())
                wb.setSheetVisibility(wb.getSheetIndex(metaSheet), SheetVisibility.VERY_HIDDEN)
            }
            val out = ByteArrayOutputStream()
            wb.write(out)
            return out.toByteArray()
        }
    }

    private fun createUser(code: String, name: String, role: UserRole = UserRole.MAKHDOOM): User {
        return User(
            id = UUID.randomUUID(),
            code = code,
            firstName = name,
            secondName = "Test",
            thirdName = "User",
            lastName = "One",
            displayName = name,
            nationalId = "12345678901234",
            phone = "01000000000",
            passwordHash = "hash",
            birthDate = LocalDate.of(2005, 1, 1),
            buildingNo = "1",
            street = "Street",
            area = "Area",
            floor = "1",
            specialMark = "Mark",
            gender = Gender.MALE,
            role = role
        )
    }

    private fun createExam(examType: ExamType): Exam {
        val level = DeaconsSchoolLevel(id = 1L, name = "Level 1")
        val creator = createUser("K00000002", "Creator", UserRole.ADMIN)
        return Exam(
            id = 1L,
            title = "Final Essay Exam",
            level = level,
            totalScore = BigDecimal("20.00"),
            examType = examType,
            startAt = Instant.now().minusSeconds(3600),
            endAt = Instant.now().plusSeconds(3600),
            createdBy = creator
        )
    }

    private fun createAttempt(exam: Exam, user: User): ExamAttempt {
        return ExamAttempt(
            id = UUID.randomUUID(),
            exam = exam,
            user = user,
            attemptStatus = ExamAttemptStatus.SUBMITTED,
            gradingStatus = SubmissionGradingStatus.PENDING_MANUAL_REVIEW,
            rawBasePointsSum = BigDecimal("20.00"),
            maxPossibleScore = BigDecimal("20.00"),
            autoGradedScore = BigDecimal("8.00"),
            manualGradedScore = null,
            totalScore = null
        )
    }

    private fun createAnswer(
        id: Long,
        attempt: ExamAttempt,
        order: Int,
        maxPoints: BigDecimal,
        status: AnswerGradingStatus,
        earned: BigDecimal?,
        isAutoGraded: Boolean = false,
        feedback: String? = null
    ): ExamAnswer {
        val question = QuestionBank(
            id = id * 10,
            level = attempt.exam.level,
            questionType = if (isAutoGraded) QuestionType.TRUE_FALSE else QuestionType.ESSAY,
            difficulty = QuestionDifficulty.MEDIUM,
            questionText = "Question $order",
            basePoints = maxPoints,
            isAutoGraded = isAutoGraded,
            createdBy = attempt.exam.createdBy
        )
        val attemptQuestion = ExamAttemptQuestion(
            id = id * 100,
            attempt = attempt,
            question = question,
            questionOrder = order,
            basePointsSnapshot = maxPoints,
            scaledPoints = maxPoints,
            optionsSeed = 1L,
            isPinned = false
        )
        return ExamAnswer(
            id = id,
            attempt = attempt,
            attemptQuestion = attemptQuestion,
            question = question,
            answerText = "Answer $order",
            gradingStatus = status,
            earnedPoints = earned,
            graderFeedback = feedback
        )
    }

    private fun createExportProjection(
        answerId: Long,
        questionId: Long = 10L,
        studentCode: String?,
        studentName: String,
        questionText: String,
        answerText: String?,
        fileUrl: String? = null,
        fileName: String? = null,
        audioDurationSeconds: Int? = null,
        questionType: QuestionType = QuestionType.ESSAY,
        difficulty: QuestionDifficulty = QuestionDifficulty.MEDIUM,
        questionHint: String? = null,
        scaledPoints: BigDecimal,
        gradingStatus: AnswerGradingStatus,
        earnedPoints: BigDecimal?
    ): ManualGradingExportRowProjection {
        val attemptId = UUID.randomUUID()
        val startedAt = Instant.parse("2026-12-19T08:00:00Z")
        val submittedAt = Instant.parse("2026-12-19T08:12:35Z")
        return object : ManualGradingExportRowProjection {
            override fun getAnswerId(): Long = answerId
            override fun getAttemptId(): UUID = attemptId
            override fun getQuestionId(): Long = questionId
            override fun getStudentCode(): String? = studentCode
            override fun getStudentName(): String = studentName
            override fun getDeaconsYearName(): String? = "Year 1"
            override fun getStartedAt(): Instant = startedAt
            override fun getSubmittedAt(): Instant? = submittedAt
            override fun getQuestionOrder(): Int = 1
            override fun getTopicName(): String? = "Liturgy"
            override fun getLessonNumber(): Int? = 2
            override fun getLessonTitle(): String? = "Intro"
            override fun getQuestionType(): QuestionType = questionType
            override fun getDifficulty(): QuestionDifficulty = difficulty
            override fun getQuestionText(): String = questionText
            override fun getQuestionHint(): String? = questionHint
            override fun getQuestionImageUrl(): String? = null
            override fun getAnswerText(): String? = answerText
            override fun getFileUrl(): String? = fileUrl
            override fun getFileName(): String? = fileName
            override fun getAudioDurationSeconds(): Int? = audioDurationSeconds
            override fun getScaledPoints(): BigDecimal = scaledPoints
            override fun getGradingStatus(): AnswerGradingStatus = gradingStatus
            override fun getGraderFeedback(): String? = null
            override fun getEarnedPoints(): BigDecimal? = earnedPoints
        }
    }

    private fun createBlankSelection(
        answerId: Long,
        blankIndex: Int,
        blankText: String
    ): AnswerBlankSelectionProjection {
        return object : AnswerBlankSelectionProjection {
            override fun getAnswerId(): Long = answerId
            override fun getBlankIndex(): Int = blankIndex
            override fun getBlankText(): String = blankText
        }
    }
}
