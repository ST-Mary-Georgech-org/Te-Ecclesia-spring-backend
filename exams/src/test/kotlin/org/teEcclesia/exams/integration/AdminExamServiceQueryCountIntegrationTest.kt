package org.teEcclesia.exams.integration

import com.google.common.truth.Truth.assertThat
import jakarta.persistence.EntityManagerFactory
import org.hibernate.Hibernate
import org.hibernate.SessionFactory
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.data.domain.PageRequest
import org.springframework.test.context.ActiveProfiles
import org.springframework.transaction.support.TransactionTemplate
import org.teEcclesia.exams.ExamsTestApplication
import org.teEcclesia.exams.entity.Exam
import org.teEcclesia.exams.entity.ExamAnswer
import org.teEcclesia.exams.entity.ExamAttempt
import org.teEcclesia.exams.entity.ExamAttemptQuestion
import org.teEcclesia.exams.entity.ExamBlueprintRule
import org.teEcclesia.exams.entity.ExamGradingLog
import org.teEcclesia.exams.entity.ExamGradingLogItem
import org.teEcclesia.exams.entity.QuestionBank
import org.teEcclesia.exams.entity.QuestionTopic
import org.teEcclesia.exams.entity.enums.AdminExamStatus
import org.teEcclesia.exams.entity.enums.AnswerGradingStatus
import org.teEcclesia.exams.entity.enums.ExamAttemptStatus
import org.teEcclesia.exams.entity.enums.GradingActionType
import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType
import org.teEcclesia.exams.entity.enums.SubmissionGradingStatus
import org.teEcclesia.exams.repository.ExamAnswerRepository
import org.teEcclesia.exams.repository.ExamAttemptQuestionRepository
import org.teEcclesia.exams.repository.ExamAttemptRepository
import org.teEcclesia.exams.repository.ExamBlueprintRuleRepository
import org.teEcclesia.exams.repository.ExamGradingLogItemRepository
import org.teEcclesia.exams.repository.ExamGradingLogRepository
import org.teEcclesia.exams.repository.ExamRepository
import org.teEcclesia.exams.repository.QuestionBankRepository
import org.teEcclesia.exams.repository.QuestionTopicRepository
import org.teEcclesia.exams.service.AdminExamService
import org.teEcclesia.identity.entity.User
import org.teEcclesia.identity.entity.enums.Gender
import org.teEcclesia.identity.entity.enums.UserRole
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolLevel
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolYear
import org.teEcclesia.identity.repository.DeaconsSchoolLevelRepository
import org.teEcclesia.identity.repository.DeaconsSchoolYearRepository
import org.teEcclesia.identity.repository.UserRepository
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

@SpringBootTest(classes = [ExamsTestApplication::class])
@ActiveProfiles("test")
class AdminExamServiceQueryCountIntegrationTest {

    @Autowired
    private lateinit var adminExamService: AdminExamService

    @Autowired
    private lateinit var examRepository: ExamRepository

    @Autowired
    private lateinit var blueprintRuleRepository: ExamBlueprintRuleRepository

    @Autowired
    private lateinit var questionBankRepository: QuestionBankRepository

    @Autowired
    private lateinit var questionTopicRepository: QuestionTopicRepository

    @Autowired
    private lateinit var levelRepository: DeaconsSchoolLevelRepository

    @Autowired
    private lateinit var yearRepository: DeaconsSchoolYearRepository

    @Autowired
    private lateinit var userRepository: UserRepository

    @Autowired
    private lateinit var attemptRepository: ExamAttemptRepository

    @Autowired
    private lateinit var attemptQuestionRepository: ExamAttemptQuestionRepository

    @Autowired
    private lateinit var answerRepository: ExamAnswerRepository

    @Autowired
    private lateinit var gradingLogRepository: ExamGradingLogRepository

    @Autowired
    private lateinit var gradingLogItemRepository: ExamGradingLogItemRepository

    @Autowired
    private lateinit var entityManagerFactory: EntityManagerFactory

    @Autowired
    private lateinit var transactionTemplate: TransactionTemplate

    private lateinit var seededCreator: User
    private lateinit var seededLevel: DeaconsSchoolLevel
    private lateinit var seededExam: Exam
    private lateinit var seededQuestion: QuestionBank
    private lateinit var seededYear1: DeaconsSchoolYear
    private lateinit var seededYear2: DeaconsSchoolYear

    @BeforeEach
    fun setUp() {
        seededCreator = userRepository.save(
            User(
                firstName = "Admin",
                secondName = "Test",
                thirdName = "User",
                lastName = "One",
                displayName = "Admin Test",
                nationalId = "12345678901234",
                phone = "+201000000001",
                passwordHash = "hash",
                birthDate = LocalDate.of(1995, 1, 1),
                buildingNo = "1",
                street = "Main",
                area = "Area",
                floor = "1",
                specialMark = "Mark",
                gender = Gender.MALE,
                role = UserRole.ADMIN
            )
        )
        seededLevel = levelRepository.save(DeaconsSchoolLevel(name = "Level 1"))
        seededYear1 = yearRepository.save(DeaconsSchoolYear(name = "Year 1"))
        seededYear2 = yearRepository.save(DeaconsSchoolYear(name = "Year 2"))
        val topic = questionTopicRepository.save(QuestionTopic(level = seededLevel, name = "طقس"))

        seededQuestion = questionBankRepository.save(
            QuestionBank(
                level = seededLevel,
                topic = topic,
                questionType = QuestionType.TRUE_FALSE,
                difficulty = QuestionDifficulty.EASY,
                questionText = "Question 1?",
                isAutoGraded = true,
                correctBoolean = true,
                createdBy = seededCreator
            )
        )

        val now = Instant.now()
        seededExam = examRepository.save(
            Exam(
                title = "Hymns Exam",
                description = "Instructions",
                level = seededLevel,
                defaultTopic = topic,
                targetYears = setOf(seededYear1, seededYear2),
                totalScore = BigDecimal("40.00"),
                shuffleQuestions = false,
                startAt = now.minusSeconds(3600),
                endAt = now.plusSeconds(3600),
                createdBy = seededCreator
            )
        )
        blueprintRuleRepository.save(
            ExamBlueprintRule(
                exam = seededExam,
                topic = topic,
                questionType = QuestionType.TRUE_FALSE,
                difficulty = QuestionDifficulty.EASY,
                questionCount = 1,
                displayOrder = 1
            )
        )
    }

    @AfterEach
    fun tearDown() {
        gradingLogItemRepository.deleteAll()
        gradingLogRepository.deleteAll()
        answerRepository.deleteAll()
        attemptQuestionRepository.deleteAll()
        attemptRepository.deleteAll()
        blueprintRuleRepository.deleteAll()
        examRepository.deleteAll()
        questionBankRepository.deleteAll()
        questionTopicRepository.deleteAll()
        yearRepository.deleteAll()
        levelRepository.deleteAll()
        userRepository.deleteAll()
    }

    @Test
    fun `getExamsByLevel should execute 5 batch queries without loading user or profiles`() {
        val statistics = entityManagerFactory.unwrap(SessionFactory::class.java).statistics
        statistics.clear()

        val page = adminExamService.getExamsByLevel(seededLevel.id, PageRequest.of(0, 15))

        assertThat(statistics.prepareStatementCount).isEqualTo(5L)
        assertThat(page.content).hasSize(1)
        val summary = page.content[0]
        assertThat(summary.id).isEqualTo(seededExam.id)
        assertThat(summary.title).isEqualTo("Hymns Exam")
        assertThat(summary.totalScore).isEquivalentAccordingToCompareTo(BigDecimal("40.00"))
        assertThat(summary.defaultTopicName).isEqualTo("طقس")
        assertThat(summary.questionCount).isEqualTo(1)
        assertThat(summary.submissionCount).isEqualTo(0)
        assertThat(summary.pendingReviewCount).isEqualTo(0)
        assertThat(summary.targetYearIds).containsExactly(seededYear1.id, seededYear2.id)
        assertThat(summary.status).isEqualTo(AdminExamStatus.ACTIVE)
    }

    @Test
    fun `loading Exam entity should keep createdBy and level lazy`() {
        val statistics = entityManagerFactory.unwrap(SessionFactory::class.java).statistics
        statistics.clear()

        transactionTemplate.execute {
            val loadedExam = examRepository.findById(seededExam.id).orElseThrow()
            assertThat(Hibernate.isInitialized(loadedExam.createdBy)).isFalse()
            assertThat(Hibernate.isInitialized(loadedExam.level)).isFalse()
        }

        assertThat(statistics.prepareStatementCount).isEqualTo(1L)
    }

    @Test
    fun `getSubmissionGradingHistory should batch load items without N+1 queries`() {
        val attempt = attemptRepository.save(
            ExamAttempt(
                exam = seededExam,
                user = seededCreator,
                attemptStatus = ExamAttemptStatus.SUBMITTED,
                submittedAt = Instant.now(),
                gradingStatus = SubmissionGradingStatus.FULLY_GRADED,
                rawBasePointsSum = BigDecimal.ONE,
                maxPossibleScore = BigDecimal("40.00"),
                autoGradedScore = BigDecimal("40.00"),
                totalScore = BigDecimal("40.00")
            )
        )
        val aq = attemptQuestionRepository.save(
            ExamAttemptQuestion(
                attempt = attempt,
                question = seededQuestion,
                questionOrder = 1,
                basePointsSnapshot = BigDecimal.ONE,
                scaledPoints = BigDecimal("40.00"),
                optionsSeed = 1L,
                isPinned = false
            )
        )
        val answer = answerRepository.save(
            ExamAnswer(
                attempt = attempt,
                attemptQuestion = aq,
                question = seededQuestion,
                selectedBoolean = true,
                gradingStatus = AnswerGradingStatus.AUTO_GRADED,
                isCorrect = true,
                earnedPoints = BigDecimal("40.00")
            )
        )
        repeat(5) { idx ->
            val log = gradingLogRepository.save(
                ExamGradingLog(
                    attempt = attempt,
                    actionType = GradingActionType.MANUAL_GRADE,
                    actor = seededCreator,
                    previousMaxScore = BigDecimal("40.00"),
                    newMaxScore = BigDecimal("40.00"),
                    previousTotalScore = BigDecimal(idx),
                    newTotalScore = BigDecimal(idx + 1)
                )
            )
            gradingLogItemRepository.save(
                ExamGradingLogItem(
                    log = log,
                    answer = answer,
                    questionOrder = 1,
                    previousPoints = BigDecimal(idx),
                    newPoints = BigDecimal(idx + 1)
                )
            )
        }

        val statistics = entityManagerFactory.unwrap(SessionFactory::class.java).statistics
        statistics.clear()

        val history = adminExamService.getSubmissionGradingHistory(seededExam.id, attempt.id, PageRequest.of(0, 10))

        assertThat(history.content).hasSize(5)
        assertThat(history.content.all { it.actorName == "Admin Test" && it.items.size == 1 }).isTrue()
        assertThat(statistics.prepareStatementCount).isAtMost(3L)
    }
}
