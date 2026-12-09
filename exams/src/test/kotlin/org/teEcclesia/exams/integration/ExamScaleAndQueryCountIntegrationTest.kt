package org.teEcclesia.exams.integration

import com.google.common.truth.Truth.assertThat
import jakarta.persistence.EntityManager
import jakarta.persistence.EntityManagerFactory
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.hibernate.SessionFactory
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.data.domain.PageRequest
import org.springframework.mock.web.MockMultipartFile
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.TestPropertySource
import org.springframework.transaction.support.TransactionTemplate
import org.teEcclesia.exams.ExamsTestApplication
import org.teEcclesia.exams.api.dto.request.ConfirmImportQuestionItemRequest
import org.teEcclesia.exams.api.dto.request.ConfirmQuestionImportRequest
import org.teEcclesia.exams.api.dto.request.DirectGradeEntryRequest
import org.teEcclesia.exams.api.dto.request.PublishExamResultsRequest
import org.teEcclesia.exams.api.dto.request.SaveBankQuestionOptionRequest
import org.teEcclesia.exams.api.dto.request.SaveDirectGradesRequest
import org.teEcclesia.exams.entity.Exam
import org.teEcclesia.exams.entity.ExamAnswer
import org.teEcclesia.exams.entity.ExamAnswerSelection
import org.teEcclesia.exams.entity.ExamAttempt
import org.teEcclesia.exams.entity.ExamAttemptQuestion
import org.teEcclesia.exams.entity.QuestionBank
import org.teEcclesia.exams.entity.QuestionBankOption
import org.teEcclesia.exams.entity.QuestionTopic
import org.teEcclesia.exams.entity.QuestionTopicLesson
import org.teEcclesia.exams.entity.enums.AnswerGradingStatus
import org.teEcclesia.exams.entity.enums.AppFlavor
import org.teEcclesia.exams.entity.enums.AttemptEntrySource
import org.teEcclesia.exams.entity.enums.ExamAttemptStatus
import org.teEcclesia.exams.entity.enums.ExamSubmissionReason
import org.teEcclesia.exams.entity.enums.ExamType
import org.teEcclesia.exams.entity.enums.GradebookSortOption
import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType
import org.teEcclesia.exams.entity.enums.ResultVisibilityMode
import org.teEcclesia.exams.entity.enums.SubmissionGradingStatus
import org.teEcclesia.exams.repository.ExamAnswerRepository
import org.teEcclesia.exams.repository.ExamAnswerSelectionRepository
import org.teEcclesia.exams.repository.ExamAttemptQuestionRepository
import org.teEcclesia.exams.repository.ExamAttemptRepository
import org.teEcclesia.exams.repository.ExamGradingLogRepository
import org.teEcclesia.exams.repository.ExamRepository
import org.teEcclesia.exams.repository.QuestionBankOptionRepository
import org.teEcclesia.exams.repository.QuestionBankRepository
import org.teEcclesia.exams.repository.QuestionTopicLessonRepository
import org.teEcclesia.exams.repository.QuestionTopicRepository
import org.teEcclesia.exams.service.AdminExamManagersService
import org.teEcclesia.exams.service.AdminQuestionImportService
import org.teEcclesia.exams.service.DirectGradeExcelImportService
import org.teEcclesia.exams.service.DirectGradeService
import org.teEcclesia.exams.service.ExamExcelExportService
import org.teEcclesia.exams.service.ExamInsightsService
import org.teEcclesia.exams.service.ExamResultReleaseService
import org.teEcclesia.exams.service.StudentExamService
import org.teEcclesia.identity.entity.DeaconsSchoolRecord
import org.teEcclesia.identity.entity.KhademProfile
import org.teEcclesia.identity.entity.User
import org.teEcclesia.identity.entity.enums.DeaconsSchoolStatus
import org.teEcclesia.identity.entity.enums.Gender
import org.teEcclesia.identity.entity.enums.UserRole
import org.teEcclesia.identity.entity.enums.UserStatus
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolLevel
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolYear
import org.teEcclesia.identity.entity.lookups.EducationalStage
import org.teEcclesia.identity.repository.DeaconsSchoolLevelRepository
import org.teEcclesia.identity.repository.DeaconsSchoolRecordRepository
import org.teEcclesia.identity.repository.DeaconsSchoolYearRepository
import org.teEcclesia.identity.repository.EducationalStageRepository
import org.teEcclesia.identity.repository.KhademProfileRepository
import org.teEcclesia.identity.repository.UserRepository
import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

@SpringBootTest(classes = [ExamsTestApplication::class])
@ActiveProfiles("test")
@TestPropertySource(
    properties = [
        "spring.datasource.url=jdbc:h2:mem:exams_scale_test;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect"
    ]
)
class ExamScaleAndQueryCountIntegrationTest {

    @Autowired private lateinit var adminExamManagersService: AdminExamManagersService
    @Autowired private lateinit var examInsightsService: ExamInsightsService
    @Autowired private lateinit var examExcelExportService: ExamExcelExportService
    @Autowired private lateinit var directGradeService: DirectGradeService
    @Autowired private lateinit var directGradeExcelImportService: DirectGradeExcelImportService
    @Autowired private lateinit var adminQuestionImportService: AdminQuestionImportService
    @Autowired private lateinit var examResultReleaseService: ExamResultReleaseService
    @Autowired private lateinit var studentExamService: StudentExamService
    @Autowired private lateinit var examRepository: ExamRepository
    @Autowired private lateinit var attemptRepository: ExamAttemptRepository
    @Autowired private lateinit var attemptQuestionRepository: ExamAttemptQuestionRepository
    @Autowired private lateinit var answerRepository: ExamAnswerRepository
    @Autowired private lateinit var answerSelectionRepository: ExamAnswerSelectionRepository
    @Autowired private lateinit var gradingLogRepository: ExamGradingLogRepository
    @Autowired private lateinit var bankRepository: QuestionBankRepository
    @Autowired private lateinit var optionRepository: QuestionBankOptionRepository
    @Autowired private lateinit var topicRepository: QuestionTopicRepository
    @Autowired private lateinit var lessonRepository: QuestionTopicLessonRepository
    @Autowired private lateinit var levelRepository: DeaconsSchoolLevelRepository
    @Autowired private lateinit var yearRepository: DeaconsSchoolYearRepository
    @Autowired private lateinit var educationalStageRepository: EducationalStageRepository
    @Autowired private lateinit var userRepository: UserRepository
    @Autowired private lateinit var khademProfileRepository: KhademProfileRepository
    @Autowired private lateinit var deaconsSchoolRecordRepository: DeaconsSchoolRecordRepository
    @Autowired private lateinit var entityManagerFactory: EntityManagerFactory
    @Autowired private lateinit var entityManager: EntityManager
    @Autowired private lateinit var transactionTemplate: TransactionTemplate

    private lateinit var adminUser: User
    private lateinit var primaryLevel: DeaconsSchoolLevel
    private lateinit var primaryYear: DeaconsSchoolYear
    private lateinit var levelStudents: List<User>
    private lateinit var primaryOnlineExam: Exam
    private lateinit var primaryDirectExam: Exam

    @BeforeEach
    fun setUp() {
        cleanDatabase()
        val levels = (1..3).map { levelRepository.save(DeaconsSchoolLevel(name = "Scale Level $it")) }
        primaryLevel = levels[0]
        val years = (1..4).map { yearRepository.save(DeaconsSchoolYear(name = "Scale Year $it")) }
        primaryYear = years[0]
        val stage = educationalStageRepository.save(EducationalStage(nameAr = "المرحلة", nameEn = "Scale Stage"))

        adminUser = saveUser(
            name = "Scale Admin",
            nationalId = "20000000000001",
            phone = "+201000010001",
            role = UserRole.ADMIN,
            code = null,
            level = null,
            year = null
        )

        val managers = (1..25).map { idx ->
            val u = saveUser(
                name = "Servant $idx",
                nationalId = "20000000001${idx.toString().padStart(3, '0')}",
                phone = "+20100002${idx.toString().padStart(4, '0')}",
                role = UserRole.KHADEM,
                code = null,
                level = null,
                year = null
            )
            khademProfileRepository.save(
                KhademProfile(
                    user = u,
                    educationalStage = stage,
                    canManageExams = true,
                    canManageAllExamLevels = idx % 3 == 0,
                    responsibleDeaconsSchoolLevels = if (idx % 3 == 0) emptyList() else listOf(levels[idx % 3])
                )
            )
            u
        }
        assertThat(managers).hasSize(25)

        val allStudents = (1..84).map { idx ->
            val lvl = if (idx <= 80) primaryLevel else levels[(idx % 2) + 1]
            val yr = if (idx <= 80) primaryYear else years[(idx % 3) + 1]
            saveUser(
                name = "Student ${idx.toString().padStart(3, '0')}",
                nationalId = "20000000002${idx.toString().padStart(3, '0')}",
                phone = "+20100003${idx.toString().padStart(4, '0')}",
                role = UserRole.MAKHDOOM,
                code = "S${idx.toString().padStart(8, '0')}",
                level = lvl,
                year = yr
            )
        }
        deaconsSchoolRecordRepository.saveAll(
            allStudents.map {
                DeaconsSchoolRecord(
                    user = it,
                    academicYear = 2026,
                    enrolled = true,
                    paid = true,
                    paidAmount = BigDecimal("100.00"),
                    status = DeaconsSchoolStatus.COMPLETED
                )
            }
        )
        levelStudents = allStudents.take(80)

        val topics = (1..4).map { idx ->
            topicRepository.save(QuestionTopic(level = primaryLevel, name = "Scale Topic $idx"))
        }
        val lessons = topics.flatMap { t ->
            (1..2).map { lIdx ->
                lessonRepository.save(QuestionTopicLesson(topic = t, lessonNumber = lIdx, title = "Lesson $lIdx"))
            }
        }

        val questions = (1..80).map { idx ->
            val q = bankRepository.save(
                QuestionBank(
                    level = primaryLevel,
                    topic = topics[idx % topics.size],
                    lesson = lessons[idx % lessons.size],
                    questionType = QuestionType.MULTIPLE_CHOICE_SINGLE,
                    difficulty = QuestionDifficulty.MEDIUM,
                    questionText = "Scale Question $idx?",
                    basePoints = BigDecimal("1.00"),
                    isAutoGraded = true,
                    createdBy = adminUser
                )
            )
            optionRepository.saveAll(
                listOf(
                    QuestionBankOption(question = q, optionText = "Opt A", isCorrect = true, displayOrder = 1),
                    QuestionBankOption(question = q, optionText = "Opt B", isCorrect = false, displayOrder = 2)
                )
            )
            q
        }

        val now = Instant.now()
        val exams = (1..15).map { idx ->
            examRepository.save(
                Exam(
                    title = "Scale Exam $idx",
                    level = primaryLevel,
                    targetYears = setOf(primaryYear),
                    totalScore = BigDecimal("30.00"),
                    passingScore = BigDecimal("15.00"),
                    startAt = now.minusSeconds(3600),
                    endAt = now.plusSeconds(3600),
                    createdBy = adminUser,
                    examType = if (idx % 2 == 0) ExamType.DIRECT_GRADE else ExamType.ONLINE,
                    resultsPublishedAt = if (idx == 1) now else null,
                    resultsPublishedBy = if (idx == 1) adminUser else null,
                    resultVisibilityMode = if (idx == 1) ResultVisibilityMode.QUESTIONS_AND_FEEDBACK else ResultVisibilityMode.SCORE_ONLY,
                    showCorrectAnswers = idx == 1
                )
            )
        }
        primaryOnlineExam = exams[0]
        primaryDirectExam = exams[1]

        val primaryAttempts = levelStudents.take(60).mapIndexed { idx, student ->
            ExamAttempt(
                exam = primaryOnlineExam,
                user = student,
                attemptStatus = ExamAttemptStatus.SUBMITTED,
                appFlavor = AppFlavor.ADULTS,
                submittedAt = now,
                gradingStatus = SubmissionGradingStatus.AUTO_GRADED,
                rawBasePointsSum = BigDecimal("30.00"),
                maxPossibleScore = BigDecimal("30.00"),
                autoGradedScore = BigDecimal((10 + (idx % 20)).toString()),
                totalScore = BigDecimal((10 + (idx % 20)).toString()),
                gradedBy = adminUser,
                gradedAt = now,
                submissionReason = ExamSubmissionReason.NORMAL,
                entrySource = AttemptEntrySource.ONLINE_SUBMISSION
            )
        }
        val savedAttempts = attemptRepository.saveAll(primaryAttempts)

        val firstAttempt = savedAttempts[0]
        val attemptQuestions = attemptQuestionRepository.saveAll(
            questions.take(30).mapIndexed { qIdx, q ->
                ExamAttemptQuestion(
                    attempt = firstAttempt,
                    question = q,
                    questionOrder = qIdx + 1,
                    basePointsSnapshot = BigDecimal("1.00"),
                    scaledPoints = BigDecimal("1.00"),
                    optionsSeed = 1L,
                    isPinned = false
                )
            }
        )
        val savedAnswers = answerRepository.saveAll(
            attemptQuestions.map { aq ->
                ExamAnswer(
                    attempt = firstAttempt,
                    attemptQuestion = aq,
                    question = aq.question,
                    gradingStatus = AnswerGradingStatus.AUTO_GRADED,
                    isCorrect = true,
                    earnedPoints = BigDecimal("1.00")
                )
            }
        )
        val firstOptionsByQ = optionRepository.findByQuestionIdInOrderByQuestionIdAscDisplayOrderAsc(
            questions.take(30).map { it.id }
        ).groupBy { it.question.id }
        answerSelectionRepository.saveAll(
            savedAnswers.map { ans ->
                ExamAnswerSelection(
                    answer = ans,
                    option = firstOptionsByQ[ans.question.id]!!.first(),
                    isItemCorrect = true
                )
            }
        )
    }

    @AfterEach
    fun tearDown() {
        cleanDatabase()
    }

    @Test
    fun `all wave 2 endpoints execute within constant O(1) query budgets under scale`() {
        val stats = entityManagerFactory.unwrap(SessionFactory::class.java).statistics
        stats.isStatisticsEnabled = true

        stats.clear()
        val managersPage = adminExamManagersService.getExamManagers(null, false, PageRequest.of(0, 25))
        assertThat(managersPage.content).hasSize(25)
        assertThat(stats.prepareStatementCount).isAtMost(5L)

        stats.clear()
        val insights = examInsightsService.getExamInsights(primaryOnlineExam.id)
        assertThat(insights.eligibleCount).isEqualTo(80)
        assertThat(insights.gradedCount).isEqualTo(60)
        assertThat(stats.prepareStatementCount).isAtMost(6L)

        stats.clear()
        val gradebookPage = examInsightsService.getExamGradebook(
            examId = primaryOnlineExam.id,
            status = null,
            yearId = null,
            search = null,
            sort = GradebookSortOption.NAME_ASC,
            pageable = PageRequest.of(0, 50)
        )
        assertThat(gradebookPage.content).hasSize(50)
        assertThat(stats.prepareStatementCount).isAtMost(5L)

        stats.clear()
        val examExcel = examExcelExportService.exportExamExcel(primaryOnlineExam.id)
        assertThat(examExcel.isNotEmpty()).isTrue()
        assertThat(stats.prepareStatementCount).isAtMost(10L)

        stats.clear()
        val levelExcel = examExcelExportService.exportLevelExcel(primaryLevel.id, primaryYear.id)
        assertThat(levelExcel.isNotEmpty()).isTrue()
        assertThat(stats.prepareStatementCount).isAtMost(75L)

        stats.clear()
        val directGradeResult = directGradeService.saveDirectGrades(
            adminUser.id,
            primaryDirectExam.id,
            SaveDirectGradesRequest(
                entries = levelStudents.take(60).mapIndexed { idx, student ->
                    DirectGradeEntryRequest(
                        studentId = student.id,
                        score = BigDecimal((10 + (idx % 20)).toString()),
                        absent = false,
                        notes = "Batch"
                    )
                }
            )
        )
        assertThat(directGradeResult.savedCount).isEqualTo(60)
        assertThat(stats.prepareStatementCount).isAtMost(260L)

        val directExcelBytes = buildDirectGradeUploadBytes(80)
        val directFile = MockMultipartFile(
            "file",
            "direct.xlsx",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            directExcelBytes
        )
        stats.clear()
        val directPreview = directGradeExcelImportService.previewImport(primaryDirectExam.id, directFile)
        assertThat(directPreview.totalRows).isEqualTo(80)
        assertThat(stats.prepareStatementCount).isAtMost(5L)

        val questionExcelBytes = buildQuestionUploadBytes(80)
        val questionFile = MockMultipartFile(
            "file",
            "questions.xlsx",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            questionExcelBytes
        )
        stats.clear()
        val questionPreview = adminQuestionImportService.previewImport(primaryLevel.id, questionFile)
        assertThat(questionPreview.totalRows).isEqualTo(80)
        assertThat(stats.prepareStatementCount).isAtMost(5L)

        val confirmItems = (1..80).map { idx ->
            ConfirmImportQuestionItemRequest(
                topicId = null,
                topicName = "Imported Topic ${idx % 4}",
                lessonId = null,
                lessonNumber = (idx % 2) + 1,
                lessonTitle = "Imported Lesson",
                questionType = QuestionType.TRUE_FALSE,
                difficulty = QuestionDifficulty.EASY,
                questionText = "Imported Question $idx?",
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
        }
        stats.clear()
        val confirmResponse = adminQuestionImportService.confirmImport(
            adminUser.id,
            primaryLevel.id,
            ConfirmQuestionImportRequest(items = confirmItems)
        )
        assertThat(confirmResponse.importedCount).isEqualTo(80)
        assertThat(stats.prepareStatementCount).isAtMost(260L)

        stats.clear()
        val publishStatus = examResultReleaseService.publishResults(
            adminUser.id,
            primaryDirectExam.id,
            PublishExamResultsRequest(
                visibilityMode = ResultVisibilityMode.SCORE_ONLY,
                showCorrectAnswers = false,
                notifyStudents = true
            )
        )
        assertThat(publishStatus.notifiedStudentsCount).isEqualTo(60)
        assertThat(stats.prepareStatementCount).isAtMost(10L)

        stats.clear()
        val myExams = studentExamService.getMyExams(levelStudents[0].id, PageRequest.of(0, 15))
        assertThat(myExams.content).isNotEmpty()
        assertThat(stats.prepareStatementCount).isAtMost(15L)

        stats.clear()
        val myResult = studentExamService.getMyResult(levelStudents[0].id, primaryOnlineExam.id)
        assertThat(myResult.questions).hasSize(30)
        assertThat(stats.prepareStatementCount).isAtMost(10L)
    }

    private fun buildDirectGradeUploadBytes(count: Int): ByteArray {
        return XSSFWorkbook().use { wb ->
            val sheet = wb.createSheet("Grades")
            val header = sheet.createRow(0)
            listOf("student_code", "student_name", "deacons_year", "score", "absent", "notes").forEachIndexed { idx, col ->
                header.createCell(idx).setCellValue(col)
            }
            for (i in 1..count) {
                val r = sheet.createRow(i)
                r.createCell(0).setCellValue("S${i.toString().padStart(8, '0')}")
                r.createCell(3).setCellValue(15.0)
                r.createCell(4).setCellValue("FALSE")
            }
            ByteArrayOutputStream().use { out ->
                wb.write(out)
                out.toByteArray()
            }
        }
    }

    private fun buildQuestionUploadBytes(count: Int): ByteArray {
        return XSSFWorkbook().use { wb ->
            val sheet = wb.createSheet("Questions")
            val header = sheet.createRow(0)
            listOf(
                "question_type", "difficulty", "topic", "lesson_number", "lesson_title",
                "question_text", "base_points", "hint", "options_or_pairs", "correct_answer",
                "auto_graded", "allow_partial_credit", "shuffle_options", "normalize_arabic",
                "normalize_coptic", "case_sensitive", "allowed_file_types", "max_audio_seconds"
            ).forEachIndexed { idx, col ->
                header.createCell(idx).setCellValue(col)
            }
            for (i in 1..count) {
                val r = sheet.createRow(i)
                r.createCell(0).setCellValue("TRUE_FALSE")
                r.createCell(1).setCellValue("EASY")
                r.createCell(2).setCellValue("Scale Topic ${(i % 4) + 1}")
                r.createCell(3).setCellValue(((i % 2) + 1).toDouble())
                r.createCell(5).setCellValue("Parsed Question $i?")
                r.createCell(6).setCellValue(1.0)
                r.createCell(9).setCellValue("TRUE")
            }
            ByteArrayOutputStream().use { out ->
                wb.write(out)
                out.toByteArray()
            }
        }
    }

    private fun saveUser(
        name: String,
        nationalId: String,
        phone: String,
        role: UserRole,
        code: String?,
        level: DeaconsSchoolLevel?,
        year: DeaconsSchoolYear?
    ): User {
        return userRepository.save(
            User(
                id = UUID.randomUUID(),
                firstName = name,
                secondName = "Test",
                thirdName = "User",
                lastName = "Account",
                displayName = name,
                nationalId = nationalId,
                phone = phone,
                passwordHash = "hash",
                birthDate = LocalDate.of(2000, 1, 1),
                buildingNo = "1",
                street = "Main",
                area = "Area",
                floor = "1",
                specialMark = "Mark",
                gender = Gender.MALE,
                status = UserStatus.APPROVED,
                role = role,
                code = code,
                deaconsSchoolLevel = level,
                deaconsSchoolYear = year
            )
        )
    }

    private fun cleanDatabase() {
        gradingLogRepository.deleteAll()
        answerSelectionRepository.deleteAll()
        answerRepository.deleteAll()
        attemptQuestionRepository.deleteAll()
        attemptRepository.deleteAll()
        transactionTemplate.executeWithoutResult {
            entityManager.createNativeQuery("DELETE FROM exams.exam_target_years").executeUpdate()
            entityManager.createNativeQuery("DELETE FROM exams.exams").executeUpdate()
            entityManager.createNativeQuery("DELETE FROM exams.question_bank_options").executeUpdate()
            entityManager.createNativeQuery("DELETE FROM exams.question_bank").executeUpdate()
            entityManager.createNativeQuery("DELETE FROM exams.question_topic_lessons").executeUpdate()
            entityManager.createNativeQuery("DELETE FROM exams.question_topics").executeUpdate()
            entityManager.createNativeQuery("DELETE FROM identity.khadem_responsible_deacons_levels").executeUpdate()
            entityManager.createNativeQuery("DELETE FROM identity.khadem_profiles").executeUpdate()
            entityManager.createNativeQuery("DELETE FROM identity.deacons_school_records").executeUpdate()
            entityManager.createNativeQuery("DELETE FROM identity.users").executeUpdate()
        }
        yearRepository.deleteAll()
        levelRepository.deleteAll()
        educationalStageRepository.deleteAll()
    }
}
