package org.teEcclesia.exams

import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.PageRequest
import org.teEcclesia.exams.api.dto.request.CreateBlueprintRuleRequest
import org.teEcclesia.exams.api.dto.request.CreateExamRequest
import org.teEcclesia.exams.engine.ExamBlueprintValidator
import org.teEcclesia.exams.engine.TextNormalizer
import org.teEcclesia.exams.entity.Exam
import org.teEcclesia.exams.entity.ExamBlueprintRule
import org.teEcclesia.exams.entity.QuestionBank
import org.teEcclesia.exams.entity.QuestionTopic
import org.teEcclesia.exams.entity.UserTestHelper
import org.teEcclesia.exams.entity.enums.AdminExamStatus
import org.teEcclesia.exams.entity.enums.ExamAttemptStatus
import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType
import org.teEcclesia.exams.entity.enums.SubmissionGradingStatus
import org.teEcclesia.exams.exception.ExamValidationException
import org.teEcclesia.exams.repository.ExamAnswerRepository
import org.teEcclesia.exams.repository.ExamAnswerSelectionRepository
import org.teEcclesia.exams.repository.ExamAttemptRepository
import org.teEcclesia.exams.repository.ExamBlueprintRuleRepository
import org.teEcclesia.exams.repository.ExamPinnedQuestionRepository
import org.teEcclesia.exams.repository.ExamRepository
import org.teEcclesia.exams.repository.QuestionBankAcceptedAnswerRepository
import org.teEcclesia.exams.repository.QuestionBankOptionRepository
import org.teEcclesia.exams.repository.QuestionBankRepository
import org.teEcclesia.exams.repository.QuestionTopicRepository
import org.teEcclesia.exams.repository.projection.AdminExamSummaryProjection
import org.teEcclesia.exams.repository.projection.ExamCountProjection
import org.teEcclesia.exams.repository.projection.ExamSubmissionStatsProjection
import org.teEcclesia.exams.repository.projection.ExamTargetYearProjection
import org.teEcclesia.exams.service.AdminExamService
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolLevel
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolYear
import org.teEcclesia.identity.repository.DeaconsSchoolLevelRepository
import org.teEcclesia.identity.repository.DeaconsSchoolYearRepository
import org.teEcclesia.identity.repository.UserRepository
import java.math.BigDecimal
import java.time.Instant

class AdminExamServiceTest {

    private val examRepository: ExamRepository = mockk()
    private val blueprintRuleRepository: ExamBlueprintRuleRepository = mockk()
    private val pinnedQuestionRepository: ExamPinnedQuestionRepository = mockk()
    private val attemptRepository: ExamAttemptRepository = mockk()
    private val answerRepository: ExamAnswerRepository = mockk()
    private val answerSelectionRepository: ExamAnswerSelectionRepository = mockk()
    private val topicRepository: QuestionTopicRepository = mockk()
    private val bankRepository: QuestionBankRepository = mockk()
    private val optionRepository: QuestionBankOptionRepository = mockk()
    private val acceptedAnswerRepository: QuestionBankAcceptedAnswerRepository = mockk()
    private val levelRepository: DeaconsSchoolLevelRepository = mockk()
    private val yearRepository: DeaconsSchoolYearRepository = mockk()
    private val userRepository: UserRepository = mockk()
    private val blueprintValidator = ExamBlueprintValidator()
    private val textNormalizer = TextNormalizer()
    private val examMediaStorageService = ExamMediaTestHelper.mockStorageService("http://cdn.test")

    private lateinit var adminExamService: AdminExamService

    @BeforeEach
    fun setUp() {
        adminExamService = AdminExamService(
            examRepository = examRepository,
            examBlueprintRuleRepository = blueprintRuleRepository,
            examPinnedQuestionRepository = pinnedQuestionRepository,
            examAttemptRepository = attemptRepository,
            examAnswerRepository = answerRepository,
            examAnswerSelectionRepository = answerSelectionRepository,
            questionTopicRepository = topicRepository,
            questionBankRepository = bankRepository,
            questionBankOptionRepository = optionRepository,
            questionBankAcceptedAnswerRepository = acceptedAnswerRepository,
            levelRepository = levelRepository,
            yearRepository = yearRepository,
            userRepository = userRepository,
            examBlueprintValidator = blueprintValidator,
            examMediaStorageService = examMediaStorageService,
            textNormalizer = textNormalizer,
            profileImageDirectory = "profile"
        )
    }

    @Test
    fun `getExamsByLevel aggregates question counts and submission stats in batch`() {
        val pageable = PageRequest.of(0, 10)
        val now = Instant.now()
        val projection = mockk<AdminExamSummaryProjection>()
        every { projection.getId() } returns 10L
        every { projection.getTitle() } returns "Hymns Exam"
        every { projection.getDescription() } returns "Desc"
        every { projection.getTotalScore() } returns BigDecimal("40.00")
        every { projection.getDefaultTopicId() } returns 5L
        every { projection.getDefaultTopicName() } returns "طقس"
        every { projection.getShuffleQuestions() } returns true
        every { projection.getStartAt() } returns now.minusSeconds(60)
        every { projection.getEndAt() } returns now.plusSeconds(3600)

        val yearProj = mockk<ExamTargetYearProjection>()
        every { yearProj.getExamId() } returns 10L
        every { yearProj.getYearId() } returns 2L

        val ruleCountProj = mockk<ExamCountProjection>()
        every { ruleCountProj.getExamId() } returns 10L
        every { ruleCountProj.getCountValue() } returns 4L

        val pinnedCountProj = mockk<ExamCountProjection>()
        every { pinnedCountProj.getExamId() } returns 10L
        every { pinnedCountProj.getCountValue() } returns 1L

        val statsProj = mockk<ExamSubmissionStatsProjection>()
        every { statsProj.getExamId() } returns 10L
        every { statsProj.getSubmissionCount() } returns 8L
        every { statsProj.getPendingReviewCount() } returns 3L

        every { examRepository.findSummariesByLevelId(1L, pageable) } returns PageImpl(listOf(projection), pageable, 1L)
        every { examRepository.findTargetYearIdsByExamIds(listOf(10L)) } returns listOf(yearProj)
        every { blueprintRuleRepository.sumRuleQuestionCountsByExamIds(listOf(10L)) } returns listOf(ruleCountProj)
        every { pinnedQuestionRepository.countPinnedByExamIds(listOf(10L)) } returns listOf(pinnedCountProj)
        every {
            attemptRepository.findSubmissionStatsByExamIds(
                listOf(10L),
                ExamAttemptStatus.SUBMITTED,
                SubmissionGradingStatus.PENDING_MANUAL_REVIEW
            )
        } returns listOf(statsProj)

        val result = adminExamService.getExamsByLevel(1L, pageable)

        assertThat(result.content).hasSize(1)
        val item = result.content[0]
        assertThat(item.questionCount).isEqualTo(5)
        assertThat(item.submissionCount).isEqualTo(8)
        assertThat(item.pendingReviewCount).isEqualTo(3)
        assertThat(item.defaultTopicName).isEqualTo("طقس")
        assertThat(item.status).isEqualTo(AdminExamStatus.ACTIVE)
    }

    @Test
    fun `createExam validates blueprint and saves exam with defaultTopic`() {
        val level = DeaconsSchoolLevel(1L, "Level 1")
        val year = DeaconsSchoolYear(2L, "Year 1")
        val topic = QuestionTopic(5L, level, "طقس")
        val creator = UserTestHelper.adminUser()
        val bankQ = QuestionBank(
            id = 100L,
            level = level,
            topic = topic,
            questionType = QuestionType.TRUE_FALSE,
            difficulty = QuestionDifficulty.EASY,
            questionText = "Q",
            isAutoGraded = true,
            correctBoolean = true,
            createdBy = creator
        )
        val now = Instant.now()

        every { levelRepository.existsById(1L) } returns true
        every { levelRepository.getReferenceById(1L) } returns level
        every { yearRepository.findAllById(listOf(2L)) } returns listOf(year)
        every { topicRepository.findByLevelIdOrderByNameAsc(1L) } returns listOf(topic)
        every { bankRepository.findActiveWithTopicByLevelId(1L) } returns listOf(bankQ)
        every { userRepository.getReferenceById(creator.id) } returns creator
        every { examRepository.save(any()) } answers { firstArg<Exam>().copy(id = 77L) }
        every { blueprintRuleRepository.saveAll(any<List<ExamBlueprintRule>>()) } answers {
            firstArg<List<ExamBlueprintRule>>().mapIndexed { idx, r -> r.copy(id = idx + 1L) }
        }

        val detail = adminExamService.createExam(
            creatorId = creator.id,
            request = CreateExamRequest(
                levelId = 1L,
                defaultTopicId = 5L,
                targetYearIds = listOf(2L),
                title = "امتحان طقس",
                description = null,
                totalScore = BigDecimal("40.00"),
                shuffleQuestions = true,
                startAt = now.minusSeconds(60),
                endAt = now.plusSeconds(3600),
                blueprintRules = listOf(
                    CreateBlueprintRuleRequest(5L, QuestionType.TRUE_FALSE, QuestionDifficulty.EASY, 1, 1)
                ),
                pinnedQuestions = emptyList()
            )
        )

        assertThat(detail.id).isEqualTo(77L)
        assertThat(detail.defaultTopicId).isEqualTo(5L)
        assertThat(detail.totalScore).isEquivalentAccordingToCompareTo(BigDecimal("40.00"))
        assertThat(detail.blueprintRules).hasSize(1)
    }

    @Test
    fun `createExam rejects invalid time range`() {
        val now = Instant.now()
        assertThrows<ExamValidationException> {
            adminExamService.createExam(
                creatorId = UserTestHelper.adminUser().id,
                request = CreateExamRequest(
                    levelId = 1L,
                    defaultTopicId = null,
                    targetYearIds = listOf(1L),
                    title = "Invalid",
                    description = null,
                    totalScore = BigDecimal("20.00"),
                    shuffleQuestions = false,
                    startAt = now.plusSeconds(100),
                    endAt = now,
                    blueprintRules = emptyList(),
                    pinnedQuestions = emptyList()
                )
            )
        }
    }
}
