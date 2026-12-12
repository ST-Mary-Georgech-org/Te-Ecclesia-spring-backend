package org.teEcclesia.exams.integration

import com.google.common.truth.Truth.assertThat
import jakarta.persistence.EntityManager
import jakarta.persistence.EntityManagerFactory
import org.hibernate.SessionFactory
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.data.domain.PageRequest
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.TestPropertySource
import org.springframework.transaction.support.TransactionTemplate
import org.teEcclesia.exams.ExamsTestApplication
import org.teEcclesia.exams.api.dto.request.CreateBlueprintRuleRequest
import org.teEcclesia.exams.api.dto.request.CreateExamRequest
import org.teEcclesia.exams.api.dto.request.CreateQuestionTopicRequest
import org.teEcclesia.exams.api.dto.request.SaveBankQuestionRequest
import org.teEcclesia.exams.api.dto.request.SubmitAnswerRequest
import org.teEcclesia.exams.api.dto.request.SubmitExamRequest
import org.teEcclesia.exams.entity.enums.ExamBlockReason
import org.teEcclesia.exams.entity.enums.ExamSubmissionReason
import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType
import org.teEcclesia.exams.entity.enums.StudentExamStatus
import org.teEcclesia.exams.exception.ExamBlockedException
import org.teEcclesia.exams.exception.ExamValidationException
import org.teEcclesia.identity.exception.ResourceNotFoundException
import org.teEcclesia.exams.repository.ExamAnswerRepository
import org.teEcclesia.exams.repository.ExamAnswerSelectionRepository
import org.teEcclesia.exams.repository.ExamAttemptQuestionRepository
import org.teEcclesia.exams.repository.ExamAttemptRepository
import org.teEcclesia.exams.repository.ExamAttendanceEventRepository
import org.teEcclesia.exams.repository.ExamBlockedUserRepository
import org.teEcclesia.exams.repository.ExamBlueprintRuleRepository
import org.teEcclesia.exams.repository.ExamGradingLogItemRepository
import org.teEcclesia.exams.repository.ExamGradingLogRepository
import org.teEcclesia.exams.repository.ExamPinnedQuestionRepository
import org.teEcclesia.exams.repository.ExamRepository
import org.teEcclesia.exams.repository.QuestionBankRepository
import org.teEcclesia.exams.repository.QuestionTopicRepository
import org.teEcclesia.exams.service.AdminExamService
import org.teEcclesia.exams.service.AdminQuestionBankService
import org.teEcclesia.exams.service.StudentExamService
import org.teEcclesia.identity.attendance.entity.ChurchService
import org.teEcclesia.identity.attendance.entity.EventAttendee
import org.teEcclesia.identity.attendance.entity.ServiceEvent
import org.teEcclesia.identity.attendance.repository.ChurchServiceRepository
import org.teEcclesia.identity.attendance.repository.EventAttendeeRepository
import org.teEcclesia.identity.attendance.repository.ServiceEventRepository
import org.teEcclesia.identity.entity.DeaconsSchoolRecord
import org.teEcclesia.identity.entity.User
import org.teEcclesia.identity.entity.enums.DeaconsSchoolStatus
import org.teEcclesia.identity.entity.enums.Gender
import org.teEcclesia.identity.entity.enums.UserRole
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolLevel
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolYear
import org.teEcclesia.identity.repository.DeaconsSchoolLevelRepository
import org.teEcclesia.identity.repository.DeaconsSchoolRecordRepository
import org.teEcclesia.identity.repository.DeaconsSchoolYearRepository
import org.teEcclesia.identity.repository.UserRepository
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

@SpringBootTest(classes = [ExamsTestApplication::class])
@ActiveProfiles("test")
@TestPropertySource(
    properties = [
        "spring.datasource.url=jdbc:h2:mem:exams_blocking_int_test;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect"
    ]
)
class ExamBlockingIntegrationTest {

    @Autowired private lateinit var adminExamService: AdminExamService
    @Autowired private lateinit var bankService: AdminQuestionBankService
    @Autowired private lateinit var studentExamService: StudentExamService
    @Autowired private lateinit var entityManagerFactory: EntityManagerFactory
    @Autowired private lateinit var entityManager: EntityManager
    @Autowired private lateinit var transactionTemplate: TransactionTemplate

    @Autowired private lateinit var userRepository: UserRepository
    @Autowired private lateinit var levelRepository: DeaconsSchoolLevelRepository
    @Autowired private lateinit var yearRepository: DeaconsSchoolYearRepository
    @Autowired private lateinit var recordRepository: DeaconsSchoolRecordRepository
    @Autowired private lateinit var churchServiceRepository: ChurchServiceRepository
    @Autowired private lateinit var serviceEventRepository: ServiceEventRepository
    @Autowired private lateinit var eventAttendeeRepository: EventAttendeeRepository

    @Autowired private lateinit var examRepository: ExamRepository
    @Autowired private lateinit var examBlockedUserRepository: ExamBlockedUserRepository
    @Autowired private lateinit var examAttendanceEventRepository: ExamAttendanceEventRepository
    @Autowired private lateinit var examBlueprintRuleRepository: ExamBlueprintRuleRepository
    @Autowired private lateinit var examPinnedQuestionRepository: ExamPinnedQuestionRepository
    @Autowired private lateinit var examAttemptRepository: ExamAttemptRepository
    @Autowired private lateinit var examAttemptQuestionRepository: ExamAttemptQuestionRepository
    @Autowired private lateinit var examAnswerRepository: ExamAnswerRepository
    @Autowired private lateinit var examAnswerSelectionRepository: ExamAnswerSelectionRepository
    @Autowired private lateinit var examGradingLogRepository: ExamGradingLogRepository
    @Autowired private lateinit var examGradingLogItemRepository: ExamGradingLogItemRepository
    @Autowired private lateinit var questionBankRepository: QuestionBankRepository
    @Autowired private lateinit var questionTopicRepository: QuestionTopicRepository

    private lateinit var admin: User
    private lateinit var studentA: User
    private lateinit var studentB: User
    private lateinit var level: DeaconsSchoolLevel
    private lateinit var year: DeaconsSchoolYear
    private lateinit var service1: ChurchService
    private lateinit var service2: ChurchService
    private lateinit var event1: ServiceEvent
    private lateinit var event2: ServiceEvent
    private var topicId: Long = 0L

    @BeforeEach
    fun setUp() {
        cleanAll()
        level = levelRepository.save(DeaconsSchoolLevel(name = "Level Block Test"))
        year = yearRepository.save(DeaconsSchoolYear(name = "Year Block Test"))
        admin = saveUser("Admin", "10000000000001", "+201100000001", UserRole.ADMIN, null, null)
        studentA = saveUser("StudentA", "10000000000002", "+201100000002", UserRole.MAKHDOOM, level, year)
        studentB = saveUser("StudentB", "10000000000003", "+201100000003", UserRole.MAKHDOOM, level, year)

        enrollStudent(studentA)
        enrollStudent(studentB)

        val topic = bankService.createTopic(level.id, CreateQuestionTopicRequest("طقس"))
        topicId = topic.id
        bankService.createQuestion(
            admin.id,
            level.id,
            SaveBankQuestionRequest(
                topicId = topicId,
                lessonId = null,
                questionType = QuestionType.TRUE_FALSE,
                difficulty = QuestionDifficulty.EASY,
                questionText = "سؤال صح أو خطأ؟",
                basePoints = BigDecimal("10.00"),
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
        )

        service1 = churchServiceRepository.save(ChurchService(name = "تسبحة", createdById = admin.id))
        service2 = churchServiceRepository.save(ChurchService(name = "ألحان", createdById = admin.id))
        event1 = serviceEventRepository.save(
            ServiceEvent(
                serviceId = service1.id,
                name = "تسبحة الجمعة",
                eventDate = LocalDate.of(2026, 12, 1),
                startTime = LocalTime.of(19, 0),
                endTime = LocalTime.of(21, 0),
                createdById = admin.id
            )
        )
        event2 = serviceEventRepository.save(
            ServiceEvent(
                serviceId = service2.id,
                name = "درس ألحان",
                eventDate = LocalDate.of(2026, 12, 3),
                startTime = LocalTime.of(18, 0),
                endTime = LocalTime.of(20, 0),
                createdById = admin.id
            )
        )
    }

    @AfterEach
    fun tearDown() {
        cleanAll()
    }

    @Test
    fun `createExam updateExam and getExamDetail with blocked users should not trigger LazyInitializationException or load User profiles`() {
        val now = Instant.now()
        val createRequest = CreateExamRequest(
            levelId = level.id,
            defaultTopicId = topicId,
            targetYearIds = listOf(year.id),
            title = "امتحان بالبلوك",
            description = "وصف",
            totalScore = BigDecimal("10.00"),
            shuffleQuestions = false,
            startAt = now.minusSeconds(60),
            endAt = now.plusSeconds(3600),
            blueprintRules = listOf(
                CreateBlueprintRuleRequest(topicId, emptyList(), QuestionType.TRUE_FALSE, QuestionDifficulty.EASY, 1, 1)
            ),
            pinnedQuestions = emptyList(),
            blockedUserIds = listOf(studentA.id),
            minAttendancePercentage = 50,
            attendanceEventIds = listOf(event1.id, event2.id),
            durationMinutes = null,
            resourceUrl = null,
            resourceLabel = null
        )

        val stats = entityManagerFactory.unwrap(SessionFactory::class.java).statistics
        stats.isStatisticsEnabled = true
        stats.clear()

        val created = adminExamService.createExam(admin.id, createRequest)
        assertThat(created.blockedUsers).hasSize(1)
        assertThat(created.blockedUsers[0].id).isEqualTo(studentA.id)
        assertThat(created.blockedUsers[0].deaconsSchoolLevelName).isEqualTo(level.name)
        assertThat(created.blockedUsers[0].deaconsSchoolYearName).isEqualTo(year.name)
        assertThat(created.minAttendancePercentage).isEqualTo(50)
        assertThat(created.attendanceEvents).hasSize(2)
        assertThat(created.attendanceEvents.map { it.serviceName }).containsExactly("تسبحة", "ألحان")

        stats.clear()
        val updated = adminExamService.updateExam(
            created.id,
            createRequest.copy(
                title = "امتحان محدث بالبلوك",
                blockedUserIds = listOf(studentA.id, studentB.id)
            )
        )
        assertThat(updated.blockedUsers).hasSize(2)
        assertThat(updated.blockedUsers.map { it.deaconsSchoolLevelName }).containsExactly(level.name, level.name)
        assertThat(stats.getEntityStatistics("org.teEcclesia.identity.entity.MakhdoomProfile").loadCount).isEqualTo(0L)
        assertThat(stats.getEntityStatistics("org.teEcclesia.identity.entity.KhademProfile").loadCount).isEqualTo(0L)
        assertThat(stats.getEntityStatistics("org.teEcclesia.identity.entity.KahenProfile").loadCount).isEqualTo(0L)
        assertThat(stats.getEntityStatistics("org.teEcclesia.identity.entity.OrdinationProfile").loadCount).isEqualTo(0L)
        assertThat(stats.getEntityStatistics("org.teEcclesia.identity.entity.ParentProfile").loadCount).isEqualTo(0L)

        stats.clear()
        val detail = adminExamService.getExamDetail(created.id)
        assertThat(detail.blockedUsers).hasSize(2)
        assertThat(detail.attendanceEvents).hasSize(2)
        assertThat(stats.getEntityStatistics("org.teEcclesia.identity.entity.MakhdoomProfile").loadCount).isEqualTo(0L)
        assertThat(stats.getEntityStatistics("org.teEcclesia.identity.entity.KhademProfile").loadCount).isEqualTo(0L)
        assertThat(stats.getEntityStatistics("org.teEcclesia.identity.entity.KahenProfile").loadCount).isEqualTo(0L)
    }

    @Test
    fun `student exam blocking should enforce manual and dynamic attendance rules and preserve submitted status`() {
        val now = Instant.now()
        val exam = adminExamService.createExam(
            admin.id,
            CreateExamRequest(
                levelId = level.id,
                defaultTopicId = topicId,
                targetYearIds = listOf(year.id),
                title = "امتحان حضور",
                description = null,
                totalScore = BigDecimal("10.00"),
                shuffleQuestions = false,
                startAt = now.minusSeconds(60),
                endAt = now.plusSeconds(3600),
                blueprintRules = listOf(
                    CreateBlueprintRuleRequest(topicId, emptyList(), QuestionType.TRUE_FALSE, QuestionDifficulty.EASY, 1, 1)
                ),
                pinnedQuestions = emptyList(),
                blockedUserIds = listOf(studentA.id),
                minAttendancePercentage = 50,
                attendanceEventIds = listOf(event1.id, event2.id),
                durationMinutes = null,
                resourceUrl = null,
                resourceLabel = null
            )
        )

        val studentAExams = studentExamService.getMyExams(studentA.id, PageRequest.of(0, 10)).content
        assertThat(studentAExams).hasSize(1)
        assertThat(studentAExams[0].status).isEqualTo(StudentExamStatus.BLOCKED)
        assertThat(studentAExams[0].blockInfo?.reason).isEqualTo(ExamBlockReason.MANUAL)
        assertThrows<ExamBlockedException> {
            studentExamService.getExamDetailsForSolving(studentA.id, exam.id, "ADULTS")
        }

        val studentBExamsBeforeAttendance = studentExamService.getMyExams(studentB.id, PageRequest.of(0, 10)).content
        assertThat(studentBExamsBeforeAttendance[0].status).isEqualTo(StudentExamStatus.BLOCKED)
        assertThat(studentBExamsBeforeAttendance[0].blockInfo?.reason).isEqualTo(ExamBlockReason.ATTENDANCE)
        assertThat(studentBExamsBeforeAttendance[0].blockInfo?.attendedEventsCount).isEqualTo(0)
        assertThat(studentBExamsBeforeAttendance[0].blockInfo?.requiredEventsCount).isEqualTo(2)
        assertThrows<ExamBlockedException> {
            studentExamService.getExamDetailsForSolving(studentB.id, exam.id, "ADULTS")
        }

        eventAttendeeRepository.save(EventAttendee(eventId = event1.id, userId = studentB.id))

        val studentBExamsAfterAttendance = studentExamService.getMyExams(studentB.id, PageRequest.of(0, 10)).content
        assertThat(studentBExamsAfterAttendance[0].status).isEqualTo(StudentExamStatus.ACTIVE)
        assertThat(studentBExamsAfterAttendance[0].blockInfo).isNull()

        val takeExam = studentExamService.getExamDetailsForSolving(studentB.id, exam.id, "ADULTS")
        assertThat(takeExam.questions).hasSize(1)
        studentExamService.submitExam(
            studentB.id,
            exam.id,
            SubmitExamRequest(
                answers = listOf(
                    SubmitAnswerRequest(
                        questionId = takeExam.questions[0].id,
                        answerText = null,
                        selectedBoolean = true,
                        selectedOptionIds = null,
                        matchedPairs = null,
                        orderedOptionIds = null,
                        blankAnswers = null,
                        fileUrl = null,
                        fileName = null,
                        fileMimeType = null,
                        fileSizeBytes = null,
                        audioDurationSeconds = null
                    )
                ),
                submissionReason = ExamSubmissionReason.NORMAL,
                submittedAt = null,
                resourceLinkOpenedAt = null,
                resourceLinkCopiedAt = null
            )
        )

        val studentBExamsAfterSubmit = studentExamService.getMyExams(studentB.id, PageRequest.of(0, 10)).content
        assertThat(studentBExamsAfterSubmit[0].status).isEqualTo(StudentExamStatus.SUBMITTED)
        assertThat(studentBExamsAfterSubmit[0].blockInfo).isNull()
    }

    @Test
    fun `exam blocking should validate invalid configs and enforce blocking on in-progress attempts and unblocking on edit`() {
        val now = Instant.now()
        val baseReq = CreateExamRequest(
            levelId = level.id,
            defaultTopicId = topicId,
            targetYearIds = listOf(year.id),
            title = "امتحان حالات خاصة",
            description = null,
            totalScore = BigDecimal("10.00"),
            shuffleQuestions = false,
            startAt = now.minusSeconds(60),
            endAt = now.plusSeconds(3600),
            blueprintRules = listOf(
                CreateBlueprintRuleRequest(topicId, emptyList(), QuestionType.TRUE_FALSE, QuestionDifficulty.EASY, 1, 1)
            ),
            pinnedQuestions = emptyList(),
            blockedUserIds = emptyList(),
            minAttendancePercentage = null,
            attendanceEventIds = emptyList(),
            durationMinutes = null,
            resourceUrl = null,
            resourceLabel = null
        )

        assertThrows<ExamValidationException> {
            adminExamService.createExam(admin.id, baseReq.copy(minAttendancePercentage = 0, attendanceEventIds = listOf(event1.id)))
        }
        assertThrows<ExamValidationException> {
            adminExamService.createExam(admin.id, baseReq.copy(minAttendancePercentage = 101, attendanceEventIds = listOf(event1.id)))
        }
        assertThrows<ExamValidationException> {
            adminExamService.createExam(admin.id, baseReq.copy(minAttendancePercentage = 50, attendanceEventIds = emptyList()))
        }
        assertThrows<ExamValidationException> {
            adminExamService.createExam(admin.id, baseReq.copy(minAttendancePercentage = null, attendanceEventIds = listOf(event1.id)))
        }
        assertThrows<ResourceNotFoundException> {
            adminExamService.createExam(admin.id, baseReq.copy(blockedUserIds = listOf(UUID.randomUUID())))
        }
        assertThrows<ResourceNotFoundException> {
            adminExamService.createExam(admin.id, baseReq.copy(minAttendancePercentage = 50, attendanceEventIds = listOf(999999L)))
        }

        val exam = adminExamService.createExam(admin.id, baseReq)
        val started = studentExamService.getExamDetailsForSolving(studentA.id, exam.id, "ADULTS")

        adminExamService.updateExam(exam.id, baseReq.copy(blockedUserIds = listOf(studentA.id)))

        assertThrows<ExamBlockedException> {
            studentExamService.getExamDetailsForSolving(studentA.id, exam.id, "ADULTS")
        }
        assertThrows<ExamBlockedException> {
            studentExamService.submitExam(
                studentA.id,
                exam.id,
                SubmitExamRequest(
                    answers = listOf(
                        SubmitAnswerRequest(
                            questionId = started.questions[0].id,
                            answerText = null,
                            selectedBoolean = true,
                            selectedOptionIds = null,
                            matchedPairs = null,
                            orderedOptionIds = null,
                            blankAnswers = null,
                            fileUrl = null,
                            fileName = null,
                            fileMimeType = null,
                            fileSizeBytes = null,
                            audioDurationSeconds = null
                        )
                    ),
                    submissionReason = ExamSubmissionReason.NORMAL,
                    submittedAt = null,
                    resourceLinkOpenedAt = null,
                    resourceLinkCopiedAt = null
                )
            )
        }

        adminExamService.updateExam(exam.id, baseReq.copy(blockedUserIds = emptyList()))
        val unblockedList = studentExamService.getMyExams(studentA.id, PageRequest.of(0, 10)).content
        assertThat(unblockedList[0].status).isEqualTo(StudentExamStatus.ACTIVE)
    }

    private fun saveUser(
        firstName: String,
        nationalId: String,
        phone: String,
        role: UserRole,
        schoolLevel: DeaconsSchoolLevel?,
        schoolYear: DeaconsSchoolYear?
    ): User {
        return userRepository.save(
            User(
                firstName = firstName,
                secondName = "Test",
                thirdName = "User",
                lastName = "Last",
                displayName = "$firstName Test",
                nationalId = nationalId,
                phone = phone,
                email = "${firstName.lowercase()}@test.com",
                passwordHash = "hash",
                gender = Gender.MALE,
                birthDate = LocalDate.of(2005, 1, 1),
                role = role,
                deaconsSchoolLevel = schoolLevel,
                deaconsSchoolYear = schoolYear,
                buildingNo = "1",
                street = "Main",
                area = "Area",
                floor = "1",
                specialMark = "Near Church"
            )
        )
    }

    private fun enrollStudent(student: User) {
        recordRepository.save(
            DeaconsSchoolRecord(
                user = student,
                academicYear = 2026,
                enrolled = true,
                paid = true,
                paidAmount = BigDecimal("100.00"),
                status = DeaconsSchoolStatus.COMPLETED
            )
        )
    }

    private fun cleanAll() {
        examGradingLogItemRepository.deleteAll()
        examGradingLogRepository.deleteAll()
        examAnswerSelectionRepository.deleteAll()
        examAnswerRepository.deleteAll()
        examAttemptQuestionRepository.deleteAll()
        examAttemptRepository.deleteAll()
        examBlockedUserRepository.deleteAll()
        examAttendanceEventRepository.deleteAll()
        examPinnedQuestionRepository.deleteAll()
        examBlueprintRuleRepository.deleteAll()
        examRepository.deleteAll()
        questionBankRepository.deleteAll()
        questionTopicRepository.deleteAll()
        eventAttendeeRepository.deleteAll()
        serviceEventRepository.deleteAll()
        recordRepository.deleteAll()
        transactionTemplate.executeWithoutResult {
            entityManager.createNativeQuery("DELETE FROM identity.church_services").executeUpdate()
            entityManager.createNativeQuery("DELETE FROM identity.users").executeUpdate()
        }
        levelRepository.deleteAll()
        yearRepository.deleteAll()
    }
}
