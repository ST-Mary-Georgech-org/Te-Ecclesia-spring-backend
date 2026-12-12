package org.teEcclesia.exams.integration

import com.google.common.truth.Truth.assertThat
import io.mockk.clearMocks
import io.mockk.slot
import io.mockk.verify
import jakarta.persistence.EntityManager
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
import org.teEcclesia.events.notifications.UserNotificationsEvent
import org.teEcclesia.events.notifications.utils.NotificationMedium
import org.teEcclesia.events.notifications.utils.NotificationType
import org.teEcclesia.events.publisher.TeEcclesiaEventPublisher
import org.teEcclesia.exams.ExamsTestApplication
import org.teEcclesia.exams.api.dto.request.CreateExamRequest
import org.teEcclesia.exams.api.dto.request.CreatePinnedQuestionRequest
import org.teEcclesia.exams.api.dto.request.CreateQuestionTopicRequest
import org.teEcclesia.exams.api.dto.request.PublishExamResultsRequest
import org.teEcclesia.exams.api.dto.request.SaveBankQuestionOptionRequest
import org.teEcclesia.exams.api.dto.request.SaveBankQuestionRequest
import org.teEcclesia.exams.api.dto.request.SubmitAnswerRequest
import org.teEcclesia.exams.api.dto.request.SubmitExamRequest
import org.teEcclesia.exams.entity.Exam
import org.teEcclesia.exams.entity.ExamAttempt
import org.teEcclesia.exams.entity.enums.AttemptEntrySource
import org.teEcclesia.exams.entity.enums.ExamAttemptStatus
import org.teEcclesia.exams.entity.enums.ExamSubmissionReason
import org.teEcclesia.exams.entity.enums.ExamType
import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType
import org.teEcclesia.exams.entity.enums.ResultVisibilityMode
import org.teEcclesia.exams.entity.enums.StudentExamStatus
import org.teEcclesia.exams.entity.enums.StudentResultStatus
import org.teEcclesia.exams.entity.enums.SubmissionGradingStatus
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
import org.teEcclesia.exams.service.ExamResultReleaseService
import org.teEcclesia.exams.service.StudentExamService
import org.teEcclesia.identity.entity.DeaconsSchoolRecord
import org.teEcclesia.identity.entity.User
import org.teEcclesia.identity.entity.enums.DeaconsSchoolStatus
import org.teEcclesia.identity.entity.enums.Gender
import org.teEcclesia.identity.entity.enums.UserRole
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolLevel
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolYear
import org.teEcclesia.identity.exception.UnauthorizedException
import org.teEcclesia.identity.repository.DeaconsSchoolLevelRepository
import org.teEcclesia.identity.repository.DeaconsSchoolRecordRepository
import org.teEcclesia.identity.repository.DeaconsSchoolYearRepository
import org.teEcclesia.identity.repository.UserRepository
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

@SpringBootTest(classes = [ExamsTestApplication::class])
@ActiveProfiles("test")
@TestPropertySource(
    properties = [
        "spring.datasource.url=jdbc:h2:mem:exams_result_release_test;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect"
    ]
)
class ExamResultReleaseIntegrationTest {

    @Autowired private lateinit var bankService: AdminQuestionBankService
    @Autowired private lateinit var adminExamService: AdminExamService
    @Autowired private lateinit var examResultReleaseService: ExamResultReleaseService
    @Autowired private lateinit var studentExamService: StudentExamService
    @Autowired private lateinit var eventPublisher: TeEcclesiaEventPublisher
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
    @Autowired private lateinit var pinnedQuestionRepository: ExamPinnedQuestionRepository
    @Autowired private lateinit var blueprintRuleRepository: ExamBlueprintRuleRepository
    @Autowired private lateinit var examRepository: ExamRepository
    @Autowired private lateinit var acceptedAnswerRepository: QuestionBankAcceptedAnswerRepository
    @Autowired private lateinit var optionRepository: QuestionBankOptionRepository
    @Autowired private lateinit var bankRepository: QuestionBankRepository
    @Autowired private lateinit var topicRepository: QuestionTopicRepository
    @Autowired private lateinit var entityManager: EntityManager
    @Autowired private lateinit var transactionTemplate: TransactionTemplate

    private lateinit var admin: User
    private lateinit var unauthorizedKhadem: User
    private lateinit var studentOne: User
    private lateinit var studentTwo: User
    private lateinit var level: DeaconsSchoolLevel
    private lateinit var year: DeaconsSchoolYear

    @BeforeEach
    fun setUp() {
        clearMocks(eventPublisher, answers = false)
        level = levelRepository.save(DeaconsSchoolLevel(name = "Release Level"))
        year = yearRepository.save(DeaconsSchoolYear(name = "Release Year 1"))

        admin = saveUser("Admin", "10000000000001", "+201000000101", UserRole.ADMIN, null, null)
        unauthorizedKhadem = saveUser("Khadem", "10000000000002", "+201000000102", UserRole.KHADEM, null, null)
        studentOne = saveUser("Student One", "10000000000003", "+201000000103", UserRole.MAKHDOOM, level, year)
        studentTwo = saveUser("Student Two", "10000000000004", "+201000000104", UserRole.MAKHDOOM, level, year)

        deaconsSchoolRecordRepository.save(
            DeaconsSchoolRecord(
                user = studentOne,
                academicYear = 2026,
                enrolled = true,
                paid = true,
                paidAmount = BigDecimal("100.00"),
                status = DeaconsSchoolStatus.COMPLETED
            )
        )
        deaconsSchoolRecordRepository.save(
            DeaconsSchoolRecord(
                user = studentTwo,
                academicYear = 2026,
                enrolled = true,
                paid = true,
                paidAmount = BigDecimal("100.00"),
                status = DeaconsSchoolStatus.COMPLETED
            )
        )
    }

    @AfterEach
    fun tearDown() {
        answerSelectionRepository.deleteAll()
        gradingLogItemRepository.deleteAll()
        gradingLogRepository.deleteAll()
        answerRepository.deleteAll()
        attemptQuestionRepository.deleteAll()
        attemptRepository.deleteAll()
        pinnedQuestionRepository.deleteAll()
        blueprintRuleRepository.deleteAll()
        examRepository.deleteAll()
        acceptedAnswerRepository.deleteAll()
        optionRepository.deleteAll()
        bankRepository.deleteAll()
        topicRepository.deleteAll()
        deaconsSchoolRecordRepository.deleteAll()
        userRepository.deleteAll()
        transactionTemplate.execute {
            entityManager.createNativeQuery(
                "UPDATE identity.users SET deacons_school_year_id = NULL, deacons_school_level_id = NULL"
            ).executeUpdate()
        }
        yearRepository.deleteAll()
        levelRepository.deleteAll()
    }

    @Test
    fun `publishResults validates visibility mode, enforces access, notifies graded students, and unpublish hides results`() {
        val topic = bankService.createTopic(level.id, CreateQuestionTopicRequest(name = "Topic 1"))
        val mcq = bankService.createQuestion(
            levelId = level.id,
            creatorId = admin.id,
            request = SaveBankQuestionRequest(
                topicId = topic.id,
                lessonId = null,
                questionType = QuestionType.MULTIPLE_CHOICE_SINGLE,
                difficulty = QuestionDifficulty.EASY,
                questionText = "2 + 2 = ?",
                basePoints = BigDecimal("10.00"),
                hint = null,
                imageUrl = null,
                isAutoGraded = true,
                shuffleOptions = false,
                allowPartialCredit = false,
                correctBoolean = null,
                caseSensitive = false,
                normalizeArabic = true,
                normalizeCopticDiacritics = false,
                allowedFileTypes = null,
                maxAudioDurationSeconds = null,
                options = listOf(
                    SaveBankQuestionOptionRequest(
                        optionText = "4",
                        imageUrl = null,
                        matchText = null,
                        displayOrder = 1,
                        correctOrder = null,
                        isCorrect = true
                    ),
                    SaveBankQuestionOptionRequest(
                        optionText = "5",
                        imageUrl = null,
                        matchText = null,
                        displayOrder = 2,
                        correctOrder = null,
                        isCorrect = false
                    )
                ),
                acceptedAnswers = emptyList()
            )
        )

        val now = Instant.now()
        val examDetail = adminExamService.createExam(
            creatorId = admin.id,
            request = CreateExamRequest(
                levelId = level.id,
                targetYearIds = listOf(year.id),
                defaultTopicId = topic.id,
                title = "Online Release Exam",
                description = null,
                totalScore = BigDecimal("10.00"),
                shuffleQuestions = false,
                startAt = now.minusSeconds(3600),
                endAt = now.plusSeconds(3600),
                minAttendancePercentage = null,
                attendanceEventIds = emptyList(),
                blockedUserIds = emptyList(),
                blueprintRules = emptyList(),
                pinnedQuestions = listOf(CreatePinnedQuestionRequest(questionId = mcq.id, displayOrder = 1)),
                examType = ExamType.ONLINE,
                passingScore = BigDecimal("5.00"),
                durationMinutes = null,
                resourceUrl = null,
                resourceLabel = null
            )
        )

        val take = studentExamService.getExamDetailsForSolving(studentOne.id, examDetail.id, "ADULTS")
        val correctOptionId = take.questions.first().options.first { it.optionText == "4" }.id
        studentExamService.submitExam(
            studentId = studentOne.id,
            examId = examDetail.id,
            request = SubmitExamRequest(
                submissionReason = ExamSubmissionReason.NORMAL,
                submittedAt = null,
                resourceLinkOpenedAt = null,
                resourceLinkCopiedAt = null,
                answers = listOf(
                    SubmitAnswerRequest(
                        questionId = mcq.id,
                        answerText = null,
                        selectedBoolean = null,
                        selectedOptionIds = listOf(correctOptionId),
                        matchedPairs = null,
                        orderedOptionIds = null,
                        blankAnswers = null,
                        fileUrl = null,
                        fileName = null,
                        fileMimeType = null,
                        fileSizeBytes = null,
                        audioDurationSeconds = null
                    )
                )
            )
        )

        val beforePublishSummary = studentExamService.getMyExams(studentOne.id, PageRequest.of(0, 10)).content.single()
        assertThat(beforePublishSummary.resultsPublished).isFalse()
        assertThat(beforePublishSummary.resultStatus).isEqualTo(StudentResultStatus.HIDDEN)
        assertThat(beforePublishSummary.earnedScore).isNull()
        assertThat(beforePublishSummary.canViewDetailedReview).isFalse()

        val notPublishedEx = assertThrows<ExamValidationException> {
            studentExamService.getMyResult(studentOne.id, examDetail.id)
        }
        assertThat(notPublishedEx.message).isEqualTo("error.exam.results_not_published")

        assertThrows<UnauthorizedException> {
            examResultReleaseService.publishResults(
                callerId = unauthorizedKhadem.id,
                examId = examDetail.id,
                request = PublishExamResultsRequest(
                    visibilityMode = ResultVisibilityMode.SCORE_ONLY,
                    showCorrectAnswers = false,
                    notifyStudents = false
                )
            )
        }

        val invalidModeEx = assertThrows<ExamValidationException> {
            examResultReleaseService.publishResults(
                callerId = admin.id,
                examId = examDetail.id,
                request = PublishExamResultsRequest(
                    visibilityMode = ResultVisibilityMode.SCORE_ONLY,
                    showCorrectAnswers = true,
                    notifyStudents = false
                )
            )
        }
        assertThat(invalidModeEx.message).isEqualTo("error.exam.show_correct_answers_requires_questions_mode")

        val releaseStatus = examResultReleaseService.publishResults(
            callerId = admin.id,
            examId = examDetail.id,
            request = PublishExamResultsRequest(
                visibilityMode = ResultVisibilityMode.QUESTIONS_AND_FEEDBACK,
                showCorrectAnswers = false,
                notifyStudents = true
            )
        )

        assertThat(releaseStatus.examId).isEqualTo(examDetail.id)
        assertThat(releaseStatus.resultsPublishedAt).isNotNull()
        assertThat(releaseStatus.resultVisibilityMode).isEqualTo(ResultVisibilityMode.QUESTIONS_AND_FEEDBACK)
        assertThat(releaseStatus.showCorrectAnswers).isFalse()
        assertThat(releaseStatus.notifiedStudentsCount).isEqualTo(1)

        val eventSlot = slot<UserNotificationsEvent>()
        verify(exactly = 1) { eventPublisher.publish(capture(eventSlot)) }
        assertThat(eventSlot.captured.notifications).hasSize(1)
        val notification = eventSlot.captured.notifications.single()
        assertThat(notification.userId).isEqualTo(studentOne.id)
        assertThat(notification.type).isEqualTo(NotificationType.SYSTEM)
        assertThat(notification.medium).isEqualTo(NotificationMedium.PUSH)
        assertThat(notification.dataPayload["action"]).isEqualTo("EXAM_RESULT")
        assertThat(notification.dataPayload["examId"]).isEqualTo(examDetail.id.toString())

        val afterPublishSummary = studentExamService.getMyExams(studentOne.id, PageRequest.of(0, 10)).content.single()
        assertThat(afterPublishSummary.resultsPublished).isTrue()
        assertThat(afterPublishSummary.resultStatus).isEqualTo(StudentResultStatus.PUBLISHED)
        assertThat(afterPublishSummary.earnedScore?.compareTo(BigDecimal("10.00"))).isEqualTo(0)
        assertThat(afterPublishSummary.passed).isTrue()
        assertThat(afterPublishSummary.canViewDetailedReview).isTrue()

        val resultWithoutKey = studentExamService.getMyResult(studentOne.id, examDetail.id)
        assertThat(resultWithoutKey.resultStatus).isEqualTo(StudentResultStatus.PUBLISHED)
        assertThat(resultWithoutKey.earnedScore?.compareTo(BigDecimal("10.00"))).isEqualTo(0)
        assertThat(resultWithoutKey.questions).hasSize(1)
        assertThat(resultWithoutKey.questions.first().options.all { it.isCorrectOption == null }).isTrue()

        examResultReleaseService.publishResults(
            callerId = admin.id,
            examId = examDetail.id,
            request = PublishExamResultsRequest(
                visibilityMode = ResultVisibilityMode.QUESTIONS_AND_FEEDBACK,
                showCorrectAnswers = true,
                notifyStudents = false
            )
        )
        val resultWithKey = studentExamService.getMyResult(studentOne.id, examDetail.id)
        assertThat(resultWithKey.questions.first().options.first { it.optionText == "4" }.isCorrectOption).isTrue()

        val unpublished = examResultReleaseService.unpublishResults(admin.id, examDetail.id)
        assertThat(unpublished.resultsPublishedAt).isNull()
        assertThrows<ExamValidationException> {
            studentExamService.getMyResult(studentOne.id, examDetail.id)
        }
    }

    @Test
    fun `direct grade exam is hidden until published, rejected on solving, and handles absent students`() {
        val now = Instant.now()
        val directExam = examRepository.save(
            Exam(
                title = "Oral Direct Exam",
                description = null,
                level = level,
                targetYears = setOf(year),
                totalScore = BigDecimal("20.00"),
                shuffleQuestions = false,
                startAt = now.minusSeconds(3600),
                endAt = now.plusSeconds(3600),
                createdBy = admin,
                examType = ExamType.DIRECT_GRADE,
                passingScore = BigDecimal("10.00")
            )
        )

        val solveEx = assertThrows<ExamValidationException> {
            studentExamService.getExamDetailsForSolving(studentOne.id, directExam.id, "ADULTS")
        }
        assertThat(solveEx.message).isEqualTo("error.exam.direct_grade_not_solvable")

        val submitEx = assertThrows<ExamValidationException> {
            studentExamService.submitExam(
                studentOne.id,
                directExam.id,
                SubmitExamRequest(
                    answers = emptyList(),
                    submissionReason = ExamSubmissionReason.NORMAL,
                    submittedAt = null,
                    resourceLinkOpenedAt = null,
                    resourceLinkCopiedAt = null
                )
            )
        }
        assertThat(submitEx.message).isEqualTo("error.exam.direct_grade_not_solvable")

        assertThat(studentExamService.getMyExams(studentOne.id, PageRequest.of(0, 10)).content).isEmpty()

        attemptRepository.save(
            ExamAttempt(
                exam = directExam,
                user = studentOne,
                attemptStatus = ExamAttemptStatus.SUBMITTED,
                submittedAt = now,
                gradingStatus = SubmissionGradingStatus.FULLY_GRADED,
                rawBasePointsSum = BigDecimal("20.00"),
                maxPossibleScore = BigDecimal("20.00"),
                manualGradedScore = BigDecimal("16.00"),
                totalScore = BigDecimal("16.00"),
                gradedBy = admin,
                gradedAt = now,
                entrySource = AttemptEntrySource.DIRECT_GRADE,
                graderNotes = "Excellent chanting"
            )
        )
        attemptRepository.save(
            ExamAttempt(
                exam = directExam,
                user = studentTwo,
                attemptStatus = ExamAttemptStatus.SUBMITTED,
                submittedAt = now,
                gradingStatus = SubmissionGradingStatus.FULLY_GRADED,
                rawBasePointsSum = BigDecimal("20.00"),
                maxPossibleScore = BigDecimal("20.00"),
                manualGradedScore = null,
                totalScore = null,
                gradedBy = admin,
                gradedAt = now,
                entrySource = AttemptEntrySource.DIRECT_GRADE,
                absentMarkedAt = now
            )
        )

        examResultReleaseService.publishResults(
            callerId = admin.id,
            examId = directExam.id,
            request = PublishExamResultsRequest(
                visibilityMode = ResultVisibilityMode.SCORE_ONLY,
                showCorrectAnswers = false,
                notifyStudents = false
            )
        )

        val studentOneSummary = studentExamService.getMyExams(studentOne.id, PageRequest.of(0, 10)).content.single()
        assertThat(studentOneSummary.examType).isEqualTo(ExamType.DIRECT_GRADE)
        assertThat(studentOneSummary.status).isEqualTo(StudentExamStatus.SUBMITTED)
        assertThat(studentOneSummary.resultStatus).isEqualTo(StudentResultStatus.PUBLISHED)
        assertThat(studentOneSummary.earnedScore?.compareTo(BigDecimal("16.00"))).isEqualTo(0)
        assertThat(studentOneSummary.passed).isTrue()
        assertThat(studentOneSummary.graderNotes).isEqualTo("Excellent chanting")
        assertThat(studentOneSummary.canViewDetailedReview).isFalse()

        val studentTwoSummary = studentExamService.getMyExams(studentTwo.id, PageRequest.of(0, 10)).content.single()
        assertThat(studentTwoSummary.status).isEqualTo(StudentExamStatus.MISSED)
        assertThat(studentTwoSummary.resultStatus).isEqualTo(StudentResultStatus.ABSENT)
        assertThat(studentTwoSummary.earnedScore).isNull()

        val studentTwoResult = studentExamService.getMyResult(studentTwo.id, directExam.id)
        assertThat(studentTwoResult.resultStatus).isEqualTo(StudentResultStatus.ABSENT)
        assertThat(studentTwoResult.earnedScore).isNull()
        assertThat(studentTwoResult.questions).isEmpty()
    }

    private fun saveUser(
        firstName: String,
        nationalId: String,
        phone: String,
        role: UserRole,
        level: DeaconsSchoolLevel?,
        year: DeaconsSchoolYear?
    ): User {
        return userRepository.save(
            User(
                firstName = firstName,
                secondName = "Test",
                thirdName = "User",
                lastName = "Entity",
                displayName = "$firstName Test",
                nationalId = nationalId,
                phone = phone,
                passwordHash = "hash",
                gender = Gender.MALE,
                birthDate = LocalDate.of(2005, 1, 1),
                buildingNo = "1",
                street = "S",
                area = "A",
                floor = "1",
                specialMark = "M",
                role = role,
                deaconsSchoolLevel = level,
                deaconsSchoolYear = year
            )
        )
    }
}
