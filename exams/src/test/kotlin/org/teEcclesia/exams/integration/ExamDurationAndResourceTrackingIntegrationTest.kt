package org.teEcclesia.exams.integration

import com.google.common.truth.Truth.assertThat
import io.mockk.every
import jakarta.persistence.EntityManager
import org.apache.poi.ss.usermodel.WorkbookFactory
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.data.domain.PageRequest
import org.springframework.mock.web.MockMultipartFile
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.TestPropertySource
import org.springframework.transaction.support.TransactionTemplate
import org.teEcclesia.exams.ExamsTestApplication
import org.teEcclesia.exams.api.dto.request.CreateExamRequest
import org.teEcclesia.exams.api.dto.request.CreatePinnedQuestionRequest
import org.teEcclesia.exams.api.dto.request.CreateQuestionTopicRequest
import org.teEcclesia.exams.api.dto.request.PublishExamResultsRequest
import org.teEcclesia.exams.api.dto.request.RecordResourceInteractionRequest
import org.teEcclesia.exams.api.dto.request.SaveBankQuestionRequest
import org.teEcclesia.exams.api.dto.request.SubmitAnswerRequest
import org.teEcclesia.exams.api.dto.request.SubmitExamRequest
import org.teEcclesia.exams.entity.enums.AdminSubmissionFilterStatus
import org.teEcclesia.exams.entity.enums.ExamSubmissionReason
import org.teEcclesia.exams.entity.enums.ExamType
import org.teEcclesia.exams.entity.enums.GradebookSortOption
import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType
import org.teEcclesia.exams.entity.enums.ResourceLinkInteractionType
import org.teEcclesia.exams.entity.enums.ResultVisibilityMode
import org.teEcclesia.exams.entity.enums.StudentExamStatus
import org.teEcclesia.exams.exception.ExamEndedException
import org.teEcclesia.exams.exception.ExamValidationException
import org.teEcclesia.exams.repository.ExamAnswerRepository
import org.teEcclesia.exams.repository.ExamAnswerSelectionRepository
import org.teEcclesia.exams.repository.ExamAttemptQuestionRepository
import org.teEcclesia.exams.repository.ExamAttemptRepository
import org.teEcclesia.exams.repository.ExamBlueprintRuleRepository
import org.teEcclesia.exams.repository.ExamGradingLogItemRepository
import org.teEcclesia.exams.repository.ExamGradingLogRepository
import org.teEcclesia.exams.repository.ExamPinnedQuestionRepository
import org.teEcclesia.exams.repository.ExamRepository
import org.teEcclesia.exams.repository.QuestionBankAcceptedAnswerRepository
import org.teEcclesia.exams.repository.QuestionBankOptionRepository
import org.teEcclesia.exams.repository.QuestionBankRepository
import org.teEcclesia.exams.repository.QuestionTopicRepository
import org.teEcclesia.exams.service.AdminExamService
import org.teEcclesia.exams.service.AdminQuestionBankService
import org.teEcclesia.exams.service.ExamExcelExportService
import org.teEcclesia.exams.service.ExamInsightsService
import org.teEcclesia.exams.service.ExamResultReleaseService
import org.teEcclesia.exams.service.StudentExamService
import org.teEcclesia.identity.entity.DeaconsSchoolRecord
import org.teEcclesia.identity.entity.User
import org.teEcclesia.identity.entity.enums.DeaconsSchoolStatus
import org.teEcclesia.identity.entity.enums.Gender
import org.teEcclesia.identity.entity.enums.UserRole
import org.teEcclesia.identity.entity.enums.UserStatus
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolLevel
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolYear
import org.teEcclesia.identity.repository.DeaconsSchoolLevelRepository
import org.teEcclesia.identity.repository.DeaconsSchoolRecordRepository
import org.teEcclesia.identity.repository.DeaconsSchoolYearRepository
import org.teEcclesia.identity.repository.UserRepository
import org.teEcclesia.storage.service.ExamMediaStorageService
import org.teEcclesia.storage.service.StoredExamMedia
import java.io.ByteArrayInputStream
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID

@SpringBootTest(classes = [ExamsTestApplication::class])
@ActiveProfiles("test")
@TestPropertySource(
    properties = [
        "spring.datasource.url=jdbc:h2:mem:exam_duration_resource_test;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect"
    ]
)
class ExamDurationAndResourceTrackingIntegrationTest {

    @Autowired private lateinit var bankService: AdminQuestionBankService
    @Autowired private lateinit var adminExamService: AdminExamService
    @Autowired private lateinit var studentExamService: StudentExamService
    @Autowired private lateinit var examInsightsService: ExamInsightsService
    @Autowired private lateinit var examExcelExportService: ExamExcelExportService
    @Autowired private lateinit var examResultReleaseService: ExamResultReleaseService
    @Autowired private lateinit var levelRepository: DeaconsSchoolLevelRepository
    @Autowired private lateinit var yearRepository: DeaconsSchoolYearRepository
    @Autowired private lateinit var userRepository: UserRepository
    @Autowired private lateinit var deaconsSchoolRecordRepository: DeaconsSchoolRecordRepository
    @Autowired private lateinit var answerSelectionRepository: ExamAnswerSelectionRepository
    @Autowired private lateinit var answerRepository: ExamAnswerRepository
    @Autowired private lateinit var gradingLogItemRepository: ExamGradingLogItemRepository
    @Autowired private lateinit var gradingLogRepository: ExamGradingLogRepository
    @Autowired private lateinit var attemptQuestionRepository: ExamAttemptQuestionRepository
    @Autowired private lateinit var attemptRepository: ExamAttemptRepository
    @Autowired private lateinit var blueprintRuleRepository: ExamBlueprintRuleRepository
    @Autowired private lateinit var pinnedQuestionRepository: ExamPinnedQuestionRepository
    @Autowired private lateinit var examRepository: ExamRepository
    @Autowired private lateinit var acceptedAnswerRepository: QuestionBankAcceptedAnswerRepository
    @Autowired private lateinit var optionRepository: QuestionBankOptionRepository
    @Autowired private lateinit var questionBankRepository: QuestionBankRepository
    @Autowired private lateinit var topicRepository: QuestionTopicRepository
    @Autowired private lateinit var entityManager: EntityManager
    @Autowired private lateinit var transactionTemplate: TransactionTemplate
    @Autowired private lateinit var examMediaStorageService: ExamMediaStorageService

    private lateinit var admin: User
    private lateinit var studentA: User
    private lateinit var studentB: User
    private lateinit var studentC: User
    private lateinit var level: DeaconsSchoolLevel
    private lateinit var year: DeaconsSchoolYear
    private var topicId: Long = 0L
    private var tfQuestionId: Long = 0L
    private var audioQuestionId: Long = 0L

    @BeforeEach
    fun setUp() {
        cleanDatabase()
        every {
            examMediaStorageService.uploadExamMedia(any(), any(), any(), any(), any())
        } answers {
            val folderName = thirdArg<String>()
            val fileName = arg<String>(3)
            StoredExamMedia(
                relativePath = "$folderName/$fileName.m4a",
                fileName = "$fileName.m4a",
                mimeType = "audio/mp4",
                sizeBytes = 4L
            )
        }
        level = levelRepository.save(DeaconsSchoolLevel(name = "المستوى الثالث"))
        year = yearRepository.save(DeaconsSchoolYear(name = "السنة الأولى"))
        admin = saveUser("Admin", "30000000000001", "+201000000301", UserRole.ADMIN, null, null, null)
        studentA = saveUser("Student A", "30000000000002", "+201000000302", UserRole.MAKHDOOM, "D00000001", level, year)
        studentB = saveUser("Student B", "30000000000003", "+201000000303", UserRole.MAKHDOOM, "D00000002", level, year)
        studentC = saveUser("Student C", "30000000000004", "+201000000304", UserRole.MAKHDOOM, "D00000003", level, year)

        deaconsSchoolRecordRepository.saveAll(
            listOf(studentA, studentB, studentC).map {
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

        val topic = bankService.createTopic(level.id, CreateQuestionTopicRequest("ألحان"))
        topicId = topic.id
        tfQuestionId = bankService.createQuestion(
            admin.id,
            level.id,
            SaveBankQuestionRequest(
                topicId = topic.id,
                lessonId = null,
                questionType = QuestionType.TRUE_FALSE,
                difficulty = QuestionDifficulty.EASY,
                questionText = "هل لحن غولغوثا يقال في الجمعة العظيمة؟",
                basePoints = BigDecimal("5.00"),
                hint = null,
                imageUrl = null,
                isAutoGraded = true,
                shuffleOptions = false,
                allowPartialCredit = false,
                correctBoolean = true,
                caseSensitive = false,
                normalizeArabic = true,
                normalizeCopticDiacritics = true,
                allowedFileTypes = null,
                maxAudioDurationSeconds = null,
                options = emptyList(),
                acceptedAnswers = emptyList()
            )
        ).id
        audioQuestionId = bankService.createQuestion(
            admin.id,
            level.id,
            SaveBankQuestionRequest(
                topicId = topic.id,
                lessonId = null,
                questionType = QuestionType.AUDIO_RECORDING,
                difficulty = QuestionDifficulty.MEDIUM,
                questionText = "سجل ربعاً من لحن بيك إثرونوس",
                basePoints = BigDecimal("5.00"),
                hint = null,
                imageUrl = null,
                isAutoGraded = false,
                shuffleOptions = false,
                allowPartialCredit = false,
                correctBoolean = null,
                caseSensitive = false,
                normalizeArabic = true,
                normalizeCopticDiacritics = true,
                allowedFileTypes = null,
                maxAudioDurationSeconds = 120,
                options = emptyList(),
                acceptedAnswers = emptyList()
            )
        ).id
    }

    @AfterEach
    fun tearDown() {
        cleanDatabase()
    }

    @Test
    fun `flexible duration entry window allows resume upload and submit past endAt while blocking new starts`() {
        val now = Instant.now().truncatedTo(ChronoUnit.MILLIS)
        val created = adminExamService.createExam(
            admin.id,
            CreateExamRequest(
                levelId = level.id,
                defaultTopicId = topicId,
                targetYearIds = listOf(year.id),
                title = "امتحان بمدة مرنة",
                description = "اختبار المدة",
                totalScore = BigDecimal("10.00"),
                shuffleQuestions = false,
                startAt = now.minusSeconds(3600),
                endAt = now.plusSeconds(600),
                blueprintRules = emptyList(),
                pinnedQuestions = listOf(
                    CreatePinnedQuestionRequest(tfQuestionId, 1),
                    CreatePinnedQuestionRequest(audioQuestionId, 2)
                ),
                blockedUserIds = emptyList(),
                minAttendancePercentage = null,
                attendanceEventIds = emptyList(),
                durationMinutes = 60,
                resourceUrl = "https://coptic.example.org/hymns/golgotha.pdf",
                resourceLabel = "ملف اللحن"
            )
        )

        val startedA = studentExamService.getExamDetailsForSolving(studentA.id, created.id, "ADULTS")
        assertThat(startedA.durationMinutes).isEqualTo(60)
        assertThat(startedA.startedAt).isNotNull()
        assertThat(startedA.effectiveEndAt).isEqualTo(startedA.startedAt!!.plusSeconds(3600))
        assertThat(startedA.resourceUrl).isEqualTo("https://coptic.example.org/hymns/golgotha.pdf")
        assertThat(startedA.resourceLabel).isEqualTo("ملف اللحن")

        val startedC = studentExamService.getExamDetailsForSolving(studentC.id, created.id, "ADULTS")

        val shiftedExamStart = now.minusSeconds(7200)
        val shiftedExamEnd = now.minusSeconds(1800)
        val shiftedStudentAStart = now.minusSeconds(2400)
        val shiftedStudentCStart = now.minusSeconds(3900)

        transactionTemplate.executeWithoutResult {
            entityManager.createNativeQuery(
                "UPDATE exams.exams SET start_at = :startAt, end_at = :endAt WHERE id = :id"
            )
                .setParameter("startAt", shiftedExamStart)
                .setParameter("endAt", shiftedExamEnd)
                .setParameter("id", created.id)
                .executeUpdate()

            entityManager.createNativeQuery(
                "UPDATE exams.exam_attempts SET started_at = :startedAt WHERE id = :id"
            )
                .setParameter("startedAt", shiftedStudentAStart)
                .setParameter("id", startedA.attemptId)
                .executeUpdate()

            entityManager.createNativeQuery(
                "UPDATE exams.exam_attempts SET started_at = :startedAt WHERE id = :id"
            )
                .setParameter("startedAt", shiftedStudentCStart)
                .setParameter("id", startedC.attemptId)
                .executeUpdate()
        }

        val myExamsA = studentExamService.getMyExams(studentA.id, PageRequest.of(0, 10)).content.single()
        assertThat(myExamsA.status).isEqualTo(StudentExamStatus.ACTIVE)
        assertThat(myExamsA.durationMinutes).isEqualTo(60)
        assertThat(myExamsA.attemptEffectiveEndAt).isEqualTo(shiftedStudentAStart.plusSeconds(3600))

        val resumedA = studentExamService.getExamDetailsForSolving(studentA.id, created.id, "ADULTS")
        assertThat(resumedA.attemptId).isEqualTo(startedA.attemptId)
        assertThat(resumedA.questions.map { it.id }).isEqualTo(startedA.questions.map { it.id })

        val audioFile = MockMultipartFile("file", "answer.m4a", "audio/mp4", byteArrayOf(1, 2, 3, 4))
        val uploadRes = studentExamService.uploadAnswerMedia(studentA.id, created.id, audioQuestionId, audioFile)
        assertThat(uploadRes.fileName).isNotEmpty()

        val submitA = studentExamService.submitExam(
            studentA.id,
            created.id,
            SubmitExamRequest(
                answers = listOf(
                    SubmitAnswerRequest(tfQuestionId, null, true, null, null, null, null, null, null, null, null, null),
                    SubmitAnswerRequest(
                        audioQuestionId, null, null, null, null, null, null,
                        uploadRes.relativePath, uploadRes.fileName, uploadRes.mimeType, uploadRes.sizeBytes, 12
                    )
                ),
                submissionReason = ExamSubmissionReason.NORMAL,
                submittedAt = null,
                resourceLinkOpenedAt = null,
                resourceLinkCopiedAt = null
            )
        )
        assertThat(submitA.attemptId).isEqualTo(startedA.attemptId)

        assertThrows<ExamEndedException> {
            studentExamService.getExamDetailsForSolving(studentB.id, created.id, "ADULTS")
        }

        assertThrows<ExamEndedException> {
            studentExamService.submitExam(
                studentC.id,
                created.id,
                SubmitExamRequest(
                    answers = listOf(
                        SubmitAnswerRequest(tfQuestionId, null, true, null, null, null, null, null, null, null, null, null),
                        SubmitAnswerRequest(audioQuestionId, null, null, null, null, null, null, null, null, null, null, null)
                    ),
                    submissionReason = ExamSubmissionReason.NORMAL,
                    submittedAt = null,
                    resourceLinkOpenedAt = null,
                    resourceLinkCopiedAt = null
                )
            )
        }

        val forcedC = studentExamService.submitExam(
            studentC.id,
            created.id,
            SubmitExamRequest(
                answers = emptyList(),
                submissionReason = ExamSubmissionReason.TIME_EXPIRED,
                submittedAt = null,
                resourceLinkOpenedAt = null,
                resourceLinkCopiedAt = null
            )
        )
        assertThat(forcedC.submittedAt).isEqualTo(shiftedStudentCStart.plusSeconds(3600))
    }

    @Test
    fun `legacy fixed end exam preserves endAt as effectiveEndAt`() {
        val now = Instant.now().truncatedTo(ChronoUnit.MILLIS)
        val created = adminExamService.createExam(
            admin.id,
            CreateExamRequest(
                levelId = level.id,
                defaultTopicId = topicId,
                targetYearIds = listOf(year.id),
                title = "امتحان ثابت النهاية",
                description = null,
                totalScore = BigDecimal("5.00"),
                shuffleQuestions = false,
                startAt = now.minusSeconds(300),
                endAt = now.plusSeconds(1800),
                blueprintRules = emptyList(),
                pinnedQuestions = listOf(CreatePinnedQuestionRequest(tfQuestionId, 1)),
                blockedUserIds = emptyList(),
                minAttendancePercentage = null,
                attendanceEventIds = emptyList(),
                durationMinutes = null,
                resourceUrl = null,
                resourceLabel = null
            )
        )

        val take = studentExamService.getExamDetailsForSolving(studentA.id, created.id, "ADULTS")
        assertThat(take.durationMinutes).isNull()
        assertThat(take.effectiveEndAt).isEqualTo(created.endAt)
        assertThat(take.resourceUrl).isNull()
        assertThat(take.resourceLabel).isNull()
    }

    @Test
    fun `silent resource tracking records live and offline timestamps exposes to admin and excel and hides from student`() {
        val now = Instant.now().truncatedTo(ChronoUnit.MILLIS)
        val created = adminExamService.createExam(
            admin.id,
            CreateExamRequest(
                levelId = level.id,
                defaultTopicId = topicId,
                targetYearIds = listOf(year.id),
                title = "امتحان بمرفق",
                description = null,
                totalScore = BigDecimal("5.00"),
                shuffleQuestions = false,
                startAt = now.minusSeconds(300),
                endAt = now.plusSeconds(3600),
                blueprintRules = emptyList(),
                pinnedQuestions = listOf(CreatePinnedQuestionRequest(tfQuestionId, 1)),
                blockedUserIds = emptyList(),
                minAttendancePercentage = null,
                attendanceEventIds = emptyList(),
                durationMinutes = 30,
                resourceUrl = "https://drive.example.com/file",
                resourceLabel = "كتاب الألحان"
            )
        )

        val takeA = studentExamService.getExamDetailsForSolving(studentA.id, created.id, "ADULTS")
        val startedA = takeA.startedAt!!.minusSeconds(10).truncatedTo(ChronoUnit.MILLIS)
        transactionTemplate.executeWithoutResult {
            entityManager.createNativeQuery("UPDATE exams.exam_attempts SET started_at = :startedAt WHERE id = :id")
                .setParameter("startedAt", startedA)
                .setParameter("id", takeA.attemptId)
                .executeUpdate()
        }
        val firstOpenAt = startedA.plusSeconds(1)
        val secondOpenAt = firstOpenAt.plusSeconds(5)
        val firstCopyAt = startedA.plusSeconds(2)

        studentExamService.recordResourceLinkInteraction(
            studentA.id,
            created.id,
            RecordResourceInteractionRequest(ResourceLinkInteractionType.OPENED, firstOpenAt)
        )
        studentExamService.recordResourceLinkInteraction(
            studentA.id,
            created.id,
            RecordResourceInteractionRequest(ResourceLinkInteractionType.OPENED, secondOpenAt)
        )
        studentExamService.recordResourceLinkInteraction(
            studentA.id,
            created.id,
            RecordResourceInteractionRequest(ResourceLinkInteractionType.COPIED, firstCopyAt)
        )

        val subA = studentExamService.submitExam(
            studentA.id,
            created.id,
            SubmitExamRequest(
                answers = listOf(
                    SubmitAnswerRequest(tfQuestionId, null, true, null, null, null, null, null, null, null, null, null)
                ),
                submissionReason = ExamSubmissionReason.NORMAL,
                submittedAt = null,
                resourceLinkOpenedAt = secondOpenAt,
                resourceLinkCopiedAt = secondOpenAt
            )
        )

        val takeB = studentExamService.getExamDetailsForSolving(studentB.id, created.id, "ADULTS")
        val startedB = takeB.startedAt!!.minusSeconds(10).truncatedTo(ChronoUnit.MILLIS)
        transactionTemplate.executeWithoutResult {
            entityManager.createNativeQuery("UPDATE exams.exam_attempts SET started_at = :startedAt WHERE id = :id")
                .setParameter("startedAt", startedB)
                .setParameter("id", takeB.attemptId)
                .executeUpdate()
        }
        val offlineOpenedAt = startedB.minusSeconds(120)
        val offlineCopiedAt = startedB.plusSeconds(3)
        val subB = studentExamService.submitExam(
            studentB.id,
            created.id,
            SubmitExamRequest(
                answers = listOf(
                    SubmitAnswerRequest(tfQuestionId, null, true, null, null, null, null, null, null, null, null, null)
                ),
                submissionReason = ExamSubmissionReason.NORMAL,
                submittedAt = startedB.plusSeconds(5),
                resourceLinkOpenedAt = offlineOpenedAt,
                resourceLinkCopiedAt = offlineCopiedAt
            )
        )

        val submissions = adminExamService.getExamSubmissions(created.id, AdminSubmissionFilterStatus.ALL, PageRequest.of(0, 10)).submissions.content
        val rowA = submissions.first { it.attemptId == subA.attemptId }
        val rowB = submissions.first { it.attemptId == subB.attemptId }
        assertThat(rowA.examResourceUrl).isEqualTo("https://drive.example.com/file")
        assertThat(rowA.resourceLinkOpenedAt).isEqualTo(firstOpenAt)
        assertThat(rowA.resourceLinkCopiedAt).isEqualTo(firstCopyAt)
        assertThat(rowB.examResourceUrl).isEqualTo("https://drive.example.com/file")
        assertThat(rowB.resourceLinkOpenedAt).isEqualTo(startedB)
        assertThat(rowB.resourceLinkCopiedAt).isEqualTo(offlineCopiedAt)

        val detailA = adminExamService.getSubmissionDetail(created.id, subA.attemptId)
        assertThat(detailA.examResourceUrl).isEqualTo("https://drive.example.com/file")
        assertThat(detailA.resourceLinkOpenedAt).isEqualTo(firstOpenAt)
        assertThat(detailA.resourceLinkCopiedAt).isEqualTo(firstCopyAt)

        val gradebook = examInsightsService.getExamGradebook(
            examId = created.id,
            status = null,
            yearId = null,
            search = null,
            sort = GradebookSortOption.NAME_ASC,
            pageable = PageRequest.of(0, 10)
        ).content
        val gbA = gradebook.first { it.studentId == studentA.id }
        val gbC = gradebook.first { it.studentId == studentC.id }
        assertThat(gbA.examResourceUrl).isEqualTo("https://drive.example.com/file")
        assertThat(gbA.resourceLinkOpenedAt).isEqualTo(firstOpenAt)
        assertThat(gbA.resourceLinkCopiedAt).isEqualTo(firstCopyAt)
        assertThat(gbC.examResourceUrl).isEqualTo("https://drive.example.com/file")
        assertThat(gbC.resourceLinkOpenedAt).isNull()
        assertThat(gbC.resourceLinkCopiedAt).isNull()

        val excelBytes = examExcelExportService.exportExamExcel(created.id)
        WorkbookFactory.create(ByteArrayInputStream(excelBytes)).use { wb ->
            val sheet = wb.getSheet("Gradebook")
            val headerRow = sheet.getRow(0)
            assertThat(headerRow.getCell(10).stringCellValue).isEqualTo("وقت فتح الامتحان (Started At)")
            assertThat(headerRow.getCell(11).stringCellValue).isEqualTo("وقت التسليم (Submitted At)")
            assertThat(headerRow.getCell(12).stringCellValue).isEqualTo("الوقت المنقضي (Duration)")
            assertThat(headerRow.getCell(13).stringCellValue).isEqualTo("تاريخ التصحيح/الرصد (Graded At)")
            assertThat(headerRow.getCell(16).stringCellValue).isEqualTo("فتح الرابط (Link Opened)")
            assertThat(headerRow.getCell(17).stringCellValue).isEqualTo("نسخ الرابط (Link Copied)")

            val studentARow = (1..sheet.lastRowNum)
                .map { sheet.getRow(it) }
                .first { it.getCell(2).stringCellValue == studentA.fullName }
            assertThat(studentARow.getCell(10).stringCellValue).isNotEmpty()
            assertThat(studentARow.getCell(11).stringCellValue).isNotEmpty()
            assertThat(studentARow.getCell(12).stringCellValue).isNotEmpty()
            assertThat(studentARow.getCell(16).stringCellValue).startsWith("✓ (")
            assertThat(studentARow.getCell(17).stringCellValue).startsWith("✓ (")

            val studentCRow = (1..sheet.lastRowNum)
                .map { sheet.getRow(it) }
                .first { it.getCell(2).stringCellValue == studentC.fullName }
            assertThat(studentCRow.getCell(10).stringCellValue).isEmpty()
            assertThat(studentCRow.getCell(11).stringCellValue).isEmpty()
            assertThat(studentCRow.getCell(12).stringCellValue).isEmpty()
        }

        examResultReleaseService.publishResults(
            admin.id,
            created.id,
            PublishExamResultsRequest(ResultVisibilityMode.SCORE_ONLY, false, false)
        )
        val myResult = studentExamService.getMyResult(studentA.id, created.id)
        assertThat(myResult.earnedScore).isEquivalentAccordingToCompareTo(BigDecimal("5.00"))
    }

    @Test
    fun `createExam validates durationMinutes and resourceUrl`() {
        val now = Instant.now().truncatedTo(ChronoUnit.MILLIS)
        val baseRequest = CreateExamRequest(
            levelId = level.id,
            defaultTopicId = topicId,
            targetYearIds = listOf(year.id),
            title = "اختبار تحقق",
            description = null,
            totalScore = BigDecimal("5.00"),
            shuffleQuestions = false,
            startAt = now.minusSeconds(60),
            endAt = now.plusSeconds(3600),
            blueprintRules = emptyList(),
            pinnedQuestions = listOf(CreatePinnedQuestionRequest(tfQuestionId, 1)),
            blockedUserIds = emptyList(),
            minAttendancePercentage = null,
            attendanceEventIds = emptyList(),
            durationMinutes = null,
            resourceUrl = null,
            resourceLabel = null
        )

        listOf(0, -5, 1441).forEach { invalidDuration ->
            val ex = assertThrows<ExamValidationException> {
                adminExamService.createExam(admin.id, baseRequest.copy(durationMinutes = invalidDuration))
            }
            assertThat(ex.message).isEqualTo("error.exam.invalid_duration_minutes")
        }

        val directDurationEx = assertThrows<ExamValidationException> {
            adminExamService.createExam(
                admin.id,
                baseRequest.copy(
                    examType = ExamType.DIRECT_GRADE,
                    pinnedQuestions = emptyList(),
                    durationMinutes = 30
                )
            )
        }
        assertThat(directDurationEx.message).isEqualTo("error.exam.invalid_duration_minutes")

        listOf("javascript:alert(1)", "ftp://example.com/file.pdf", "not-a-url", "https://example.com/" + "a".repeat(2040)).forEach { badUrl ->
            val ex = assertThrows<ExamValidationException> {
                adminExamService.createExam(admin.id, baseRequest.copy(resourceUrl = badUrl))
            }
            assertThat(ex.message).isEqualTo("error.exam.invalid_resource_url")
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
        gradingLogItemRepository.deleteAll()
        gradingLogRepository.deleteAll()
        answerSelectionRepository.deleteAll()
        answerRepository.deleteAll()
        attemptQuestionRepository.deleteAll()
        attemptRepository.deleteAll()
        pinnedQuestionRepository.deleteAll()
        blueprintRuleRepository.deleteAll()
        examRepository.deleteAll()
        acceptedAnswerRepository.deleteAll()
        optionRepository.deleteAll()
        questionBankRepository.deleteAll()
        topicRepository.deleteAll()
        deaconsSchoolRecordRepository.deleteAll()
        userRepository.deleteAll()
        transactionTemplate.executeWithoutResult {
            entityManager.createNativeQuery(
                "UPDATE identity.users SET deacons_school_year_id = NULL, deacons_school_level_id = NULL"
            ).executeUpdate()
        }
        yearRepository.deleteAll()
        levelRepository.deleteAll()
    }
}
