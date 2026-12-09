package org.teEcclesia.exams.integration

import com.google.common.truth.Truth.assertThat
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.mock.web.MockMultipartFile
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.TestPropertySource
import org.teEcclesia.exams.ExamsTestApplication
import org.teEcclesia.exams.api.dto.request.ConfirmImportQuestionItemRequest
import org.teEcclesia.exams.api.dto.request.ConfirmQuestionImportRequest
import org.teEcclesia.exams.api.dto.request.SaveBankQuestionAcceptedAnswerRequest
import org.teEcclesia.exams.api.dto.request.SaveBankQuestionOptionRequest
import org.teEcclesia.exams.entity.QuestionTopic
import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType
import org.teEcclesia.exams.exception.ExamValidationException
import org.teEcclesia.exams.repository.QuestionBankAcceptedAnswerRepository
import org.teEcclesia.exams.repository.QuestionBankOptionRepository
import org.teEcclesia.exams.repository.QuestionBankRepository
import org.teEcclesia.exams.repository.QuestionTopicLessonRepository
import org.teEcclesia.exams.repository.QuestionTopicRepository
import org.teEcclesia.exams.service.AdminQuestionImportService
import org.teEcclesia.exams.service.QuestionTemplateGenerator
import org.teEcclesia.i18n.I18nConfig
import org.teEcclesia.i18n.I18nService
import org.teEcclesia.identity.entity.User
import org.teEcclesia.identity.entity.enums.Gender
import org.teEcclesia.identity.entity.enums.UserRole
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolLevel
import org.teEcclesia.identity.repository.DeaconsSchoolLevelRepository
import org.teEcclesia.identity.repository.UserRepository
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.time.LocalDate

@SpringBootTest(classes = [ExamsTestApplication::class])
@Import(I18nConfig::class, I18nService::class)
@ActiveProfiles("test")
@TestPropertySource(
    properties = [
        "spring.datasource.url=jdbc:h2:mem:exams_excel_import_test;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect"
    ]
)
class QuestionExcelImportIntegrationTest {

    @Autowired private lateinit var importService: AdminQuestionImportService
    @Autowired private lateinit var levelRepository: DeaconsSchoolLevelRepository
    @Autowired private lateinit var userRepository: UserRepository
    @Autowired private lateinit var topicRepository: QuestionTopicRepository
    @Autowired private lateinit var lessonRepository: QuestionTopicLessonRepository
    @Autowired private lateinit var bankRepository: QuestionBankRepository
    @Autowired private lateinit var optionRepository: QuestionBankOptionRepository
    @Autowired private lateinit var acceptedAnswerRepository: QuestionBankAcceptedAnswerRepository

    private lateinit var admin: User
    private lateinit var level: DeaconsSchoolLevel
    private lateinit var existingTopic: QuestionTopic

    @BeforeEach
    fun setUp() {
        level = levelRepository.save(DeaconsSchoolLevel(name = "Level Import"))
        admin = userRepository.save(
            User(
                firstName = "Admin",
                secondName = "Import",
                thirdName = "Test",
                lastName = "User",
                displayName = "Admin Import",
                nationalId = "99999999999901",
                phone = "+201000000901",
                passwordHash = "hash",
                birthDate = LocalDate.of(1990, 1, 1),
                buildingNo = "1",
                street = "S",
                area = "A",
                floor = "1",
                specialMark = "M",
                gender = Gender.MALE,
                role = UserRole.ADMIN
            )
        )
        existingTopic = topicRepository.save(QuestionTopic(level = level, name = "العقيدة"))
    }

    @AfterEach
    fun tearDown() {
        acceptedAnswerRepository.deleteAll()
        optionRepository.deleteAll()
        bankRepository.deleteAll()
        lessonRepository.deleteAll()
        topicRepository.deleteAll()
        userRepository.deleteAll()
        levelRepository.deleteAll()
    }

    @Test
    fun `template round-trip and preview parses all 10 question types cleanly`() {
        val templateBytes = importService.generateTemplate(level.id)
        val populatedBytes = XSSFWorkbook(ByteArrayInputStream(templateBytes)).use { wb ->
            assertThat(wb.numberOfSheets).isEqualTo(3)
            assertThat(wb.getSheet(QuestionTemplateGenerator.QUESTIONS_SHEET)).isNotNull()
            assertThat(wb.getSheet(QuestionTemplateGenerator.INSTRUCTIONS_SHEET)).isNotNull()
            val lookupsIdx = wb.getSheetIndex(QuestionTemplateGenerator.LOOKUPS_SHEET)
            assertThat(lookupsIdx).isAtLeast(0)
            assertThat(wb.isSheetHidden(lookupsIdx)).isTrue()

            val lookupsSheet = wb.getSheetAt(lookupsIdx)
            assertThat(lookupsSheet.getRow(1).getCell(2).stringCellValue).isEqualTo("العقيدة")

            val questionsSheet = wb.getSheet(QuestionTemplateGenerator.QUESTIONS_SHEET)
            QuestionTemplateGenerator.EXAMPLE_ROWS.forEachIndexed { idx, values ->
                val row = questionsSheet.createRow(idx + 1)
                values.forEachIndexed { colIdx, value ->
                    row.createCell(colIdx).setCellValue(value)
                }
            }
            ByteArrayOutputStream().use { out ->
                wb.write(out)
                out.toByteArray()
            }
        }

        val multipartFile = MockMultipartFile(
            "file",
            "questions.xlsx",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            populatedBytes
        )

        val preview = importService.previewImport(level.id, multipartFile)

        assertThat(preview.totalRows).isEqualTo(10)
        assertThat(preview.validCount).isEqualTo(10)
        assertThat(preview.invalidCount).isEqualTo(0)
        assertThat(preview.items.map { it.questionType }).containsExactlyElementsIn(QuestionType.entries).inOrder()
        assertThat(preview.newTopicsToCreate).contains("الطقس")
        assertThat(preview.newTopicsToCreate).doesNotContain("العقيدة")
        assertThat(preview.newLessonsToCreate.any { it.topicName == "العقيدة" && it.lessonNumber == 1 }).isTrue()
        assertThat(preview.items.first().rowNumber).isEqualTo(2)
        assertThat(preview.items.first().topicId).isEqualTo(existingTopic.id)
        assertThat(preview.items.first().isNewTopic).isFalse()

        val confirmRequest = ConfirmQuestionImportRequest(
            items = preview.items.map { item ->
                ConfirmImportQuestionItemRequest(
                    topicId = item.topicId,
                    topicName = item.topicName,
                    lessonId = item.lessonId,
                    lessonNumber = item.lessonNumber,
                    lessonTitle = item.lessonTitle,
                    questionType = item.questionType!!,
                    difficulty = item.difficulty!!,
                    questionText = item.questionText,
                    basePoints = item.basePoints,
                    hint = item.hint,
                    imageUrl = null,
                    isAutoGraded = item.isAutoGraded,
                    shuffleOptions = item.shuffleOptions,
                    allowPartialCredit = item.allowPartialCredit,
                    correctBoolean = item.correctBoolean,
                    caseSensitive = item.caseSensitive,
                    normalizeArabic = item.normalizeArabic,
                    normalizeCopticDiacritics = item.normalizeCopticDiacritics,
                    allowedFileTypes = item.allowedFileTypes,
                    maxAudioDurationSeconds = item.maxAudioDurationSeconds,
                    options = item.options,
                    acceptedAnswers = item.acceptedAnswers
                )
            }
        )

        val confirmResult = importService.confirmImport(admin.id, level.id, confirmRequest)

        assertThat(confirmResult.importedCount).isEqualTo(10)
        assertThat(confirmResult.createdTopicsCount).isEqualTo(5)
        assertThat(confirmResult.createdLessonsCount).isEqualTo(6)
        assertThat(confirmResult.questionIds).hasSize(10)
        assertThat(bankRepository.count()).isEqualTo(10)
        assertThat(topicRepository.findByLevelIdOrderByNameAsc(level.id)).hasSize(6)
    }

    @Test
    fun `previewImport flags invalid rows with exact rowNumber and errors`() {
        val bytes = buildWorkbookBytes(
            listOf(
                listOf("INVALID_TYPE", "EASY", "", "", "", "Question 1", "1.00", "", "", "", "", "", "", "", "", "", "", ""),
                listOf("MULTIPLE_CHOICE_SINGLE", "BAD_DIFF", "", "1", "", "Question 2", "0", "", "OnlyOne", "1", "", "", "", "", "", "", "", ""),
                listOf("AUDIO_RECORDING", "HARD", "العقيدة", "", "", "Record", "2.00", "", "", "", "", "", "", "", "", "", "", "999")
            )
        )

        val file = MockMultipartFile(
            "file",
            "invalid.xlsx",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            bytes
        )

        val preview = importService.previewImport(level.id, file)

        assertThat(preview.totalRows).isEqualTo(3)
        assertThat(preview.validCount).isEqualTo(0)
        assertThat(preview.invalidCount).isEqualTo(3)
        assertThat(preview.items[0].rowNumber).isEqualTo(2)
        assertThat(preview.items[0].valid).isFalse()
        assertThat(preview.items[0].errors).isNotEmpty()
        assertThat(preview.items[1].rowNumber).isEqualTo(3)
        assertThat(preview.items[1].errors.size).isAtLeast(4)
        assertThat(preview.items[2].rowNumber).isEqualTo(4)
        assertThat(preview.items[2].errors).hasSize(1)
    }

    @Test
    fun `previewImport rejects non-xlsx file and empty file`() {
        val badExtFile = MockMultipartFile("file", "questions.csv", "text/csv", "a,b,c".toByteArray())
        assertThrows<ExamValidationException> {
            importService.previewImport(level.id, badExtFile)
        }

        val emptyFile = MockMultipartFile("file", "empty.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", ByteArray(0))
        assertThrows<ExamValidationException> {
            importService.previewImport(level.id, emptyFile)
        }
    }

    @Test
    fun `confirmImport rolls back entire batch if any item fails validation`() {
        val validItem = ConfirmImportQuestionItemRequest(
            topicId = null,
            topicName = "Rollback Topic",
            lessonId = null,
            lessonNumber = 1,
            lessonTitle = "Lesson 1",
            questionType = QuestionType.TRUE_FALSE,
            difficulty = QuestionDifficulty.EASY,
            questionText = "Valid question",
            basePoints = BigDecimal("1.00"),
            hint = null,
            imageUrl = null,
            isAutoGraded = true,
            shuffleOptions = false,
            allowPartialCredit = false,
            correctBoolean = true,
            caseSensitive = false,
            normalizeArabic = true,
            normalizeCopticDiacritics = false,
            allowedFileTypes = null,
            maxAudioDurationSeconds = null,
            options = emptyList(),
            acceptedAnswers = emptyList()
        )
        val invalidItem = ConfirmImportQuestionItemRequest(
            topicId = null,
            topicName = "Rollback Topic",
            lessonId = null,
            lessonNumber = null,
            lessonTitle = null,
            questionType = QuestionType.MULTIPLE_CHOICE_SINGLE,
            difficulty = QuestionDifficulty.MEDIUM,
            questionText = "Broken MCQ",
            basePoints = BigDecimal("1.00"),
            hint = null,
            imageUrl = null,
            isAutoGraded = true,
            shuffleOptions = true,
            allowPartialCredit = false,
            correctBoolean = null,
            caseSensitive = false,
            normalizeArabic = true,
            normalizeCopticDiacritics = false,
            allowedFileTypes = null,
            maxAudioDurationSeconds = null,
            options = listOf(
                SaveBankQuestionOptionRequest("A", null, null, 1, null, false),
                SaveBankQuestionOptionRequest("B", null, null, 2, null, false)
            ),
            acceptedAnswers = emptyList()
        )

        assertThrows<ExamValidationException> {
            importService.confirmImport(
                admin.id,
                level.id,
                ConfirmQuestionImportRequest(items = listOf(validItem, invalidItem))
            )
        }

        assertThat(bankRepository.count()).isEqualTo(0)
        assertThat(topicRepository.findByLevelIdOrderByNameAsc(level.id)).hasSize(1)
        assertThat(lessonRepository.count()).isEqualTo(0)
    }

    private fun buildWorkbookBytes(rows: List<List<String>>): ByteArray {
        XSSFWorkbook().use { wb ->
            val sheet = wb.createSheet(QuestionTemplateGenerator.QUESTIONS_SHEET)
            val header = sheet.createRow(0)
            QuestionTemplateGenerator.HEADERS.forEachIndexed { idx, name ->
                header.createCell(idx).setCellValue(name)
            }
            rows.forEachIndexed { rowIdx, values ->
                val row = sheet.createRow(rowIdx + 1)
                values.forEachIndexed { colIdx, value ->
                    row.createCell(colIdx).setCellValue(value)
                }
            }
            ByteArrayOutputStream().use { out ->
                wb.write(out)
                return out.toByteArray()
            }
        }
    }
}
