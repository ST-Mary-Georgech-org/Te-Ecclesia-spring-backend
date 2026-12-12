package org.teEcclesia.exams

import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.justRun
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.PageRequest
import org.teEcclesia.exams.api.dto.request.CreateBlueprintRuleRequest
import org.teEcclesia.exams.api.dto.request.CreateExamRequest
import org.teEcclesia.exams.api.dto.request.GradeAnswerRequest
import org.teEcclesia.exams.api.dto.request.GradeSubmissionRequest
import org.teEcclesia.exams.api.dto.request.UpdateAttemptMaxScoreRequest
import org.teEcclesia.exams.engine.ExamAttemptSampler
import org.teEcclesia.exams.engine.ExamBlueprintValidator
import org.teEcclesia.exams.engine.ExamQuestionResponseMapper
import org.teEcclesia.exams.engine.TextNormalizer
import org.teEcclesia.exams.entity.Exam
import org.teEcclesia.exams.entity.ExamAnswer
import org.teEcclesia.exams.entity.ExamAttempt
import org.teEcclesia.exams.entity.ExamAttemptQuestion
import org.teEcclesia.exams.entity.ExamBlueprintRule
import org.teEcclesia.exams.entity.ExamGradingLog
import org.teEcclesia.exams.entity.ExamGradingLogItem
import org.teEcclesia.exams.entity.ExamPinnedQuestion
import org.teEcclesia.exams.entity.QuestionBank
import org.teEcclesia.exams.entity.QuestionBankOption
import org.teEcclesia.exams.entity.QuestionTopic
import org.teEcclesia.exams.entity.UserTestHelper
import org.teEcclesia.exams.entity.enums.AdminExamStatus
import org.teEcclesia.exams.entity.enums.AnswerGradingStatus
import org.teEcclesia.exams.entity.enums.ExamAttemptStatus
import org.teEcclesia.exams.entity.enums.ExamType
import org.teEcclesia.exams.entity.enums.GradingActionType
import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType
import org.teEcclesia.exams.entity.enums.SubmissionGradingStatus
import org.teEcclesia.exams.exception.ExamNotFoundException
import org.teEcclesia.exams.exception.ExamValidationException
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
import org.teEcclesia.exams.repository.QuestionBankAcceptedAnswerRepository
import org.teEcclesia.exams.repository.QuestionBankOptionRepository
import org.teEcclesia.exams.repository.QuestionBankRepository
import org.teEcclesia.exams.repository.QuestionTopicLessonRepository
import org.teEcclesia.exams.repository.QuestionTopicRepository
import org.teEcclesia.exams.repository.projection.AdminExamSummaryProjection
import org.teEcclesia.exams.repository.projection.ExamCountProjection
import org.teEcclesia.exams.repository.projection.ExamSubmissionStatsProjection
import org.teEcclesia.exams.repository.projection.ExamTargetYearProjection
import org.teEcclesia.exams.repository.projection.QuestionPoolCandidateProjection
import org.teEcclesia.exams.service.AdminExamService
import org.teEcclesia.identity.attendance.repository.ServiceEventRepository
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolLevel
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolYear
import org.teEcclesia.identity.repository.DeaconsSchoolLevelRepository
import org.teEcclesia.identity.repository.DeaconsSchoolYearRepository
import org.teEcclesia.identity.repository.UserRepository
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

class AdminExamServiceTest {

    private val examRepository: ExamRepository = mockk()
    private val blueprintRuleRepository: ExamBlueprintRuleRepository = mockk()
    private val pinnedQuestionRepository: ExamPinnedQuestionRepository = mockk()
    private val blockedUserRepository: ExamBlockedUserRepository = mockk()
    private val attendanceEventRepository: ExamAttendanceEventRepository = mockk()
    private val serviceEventRepository: ServiceEventRepository = mockk()
    private val attemptRepository: ExamAttemptRepository = mockk()
    private val attemptQuestionRepository: ExamAttemptQuestionRepository = mockk()
    private val answerRepository: ExamAnswerRepository = mockk()
    private val answerSelectionRepository: ExamAnswerSelectionRepository = mockk()
    private val gradingLogRepository: ExamGradingLogRepository = mockk()
    private val gradingLogItemRepository: ExamGradingLogItemRepository = mockk()
    private val topicRepository: QuestionTopicRepository = mockk()
    private val topicLessonRepository: QuestionTopicLessonRepository = mockk()
    private val bankRepository: QuestionBankRepository = mockk()
    private val optionRepository: QuestionBankOptionRepository = mockk()
    private val acceptedAnswerRepository: QuestionBankAcceptedAnswerRepository = mockk()
    private val levelRepository: DeaconsSchoolLevelRepository = mockk()
    private val yearRepository: DeaconsSchoolYearRepository = mockk()
    private val userRepository: UserRepository = mockk()
    private val blueprintValidator = ExamBlueprintValidator()
    private val examAttemptSampler = ExamAttemptSampler()
    private val textNormalizer = TextNormalizer()
    private val examMediaStorageService = ExamMediaTestHelper.mockStorageService("http://cdn.test")
    private val examQuestionResponseMapper = ExamQuestionResponseMapper(optionRepository, examMediaStorageService, textNormalizer)

    private lateinit var adminExamService: AdminExamService

    @BeforeEach
    fun setUp() {
        every { blockedUserRepository.findBlockedUserSummariesByExamId(any()) } returns emptyList()
        every { attendanceEventRepository.findEventIdsByExamId(any()) } returns emptyList()
        justRun { blockedUserRepository.deleteByExamId(any()) }
        justRun { attendanceEventRepository.deleteByExamId(any()) }
        adminExamService = AdminExamService(
            examRepository = examRepository,
            examBlueprintRuleRepository = blueprintRuleRepository,
            examPinnedQuestionRepository = pinnedQuestionRepository,
            examBlockedUserRepository = blockedUserRepository,
            examAttendanceEventRepository = attendanceEventRepository,
            examAttemptRepository = attemptRepository,
            examAttemptQuestionRepository = attemptQuestionRepository,
            examAnswerRepository = answerRepository,
            examAnswerSelectionRepository = answerSelectionRepository,
            examGradingLogRepository = gradingLogRepository,
            examGradingLogItemRepository = gradingLogItemRepository,
            questionTopicRepository = topicRepository,
            questionTopicLessonRepository = topicLessonRepository,
            questionBankRepository = bankRepository,
            questionBankOptionRepository = optionRepository,
            questionBankAcceptedAnswerRepository = acceptedAnswerRepository,
            levelRepository = levelRepository,
            yearRepository = yearRepository,
            userRepository = userRepository,
            serviceEventRepository = serviceEventRepository,
            examBlueprintValidator = blueprintValidator,
            examAttemptSampler = examAttemptSampler,
            examQuestionResponseMapper = examQuestionResponseMapper,
            examMediaStorageService = examMediaStorageService,
            textNormalizer = textNormalizer,
            profileImageDirectory = "profile"
        )
    }

    private fun poolCandidateProjection(q: QuestionBank): QuestionPoolCandidateProjection {
        return mockk<QuestionPoolCandidateProjection> {
            every { getId() } returns q.id
            every { getLevelId() } returns q.level.id
            every { getTopicId() } returns q.topic?.id
            every { getLessonId() } returns q.lesson?.id
            every { getQuestionType() } returns q.questionType
            every { getDifficulty() } returns q.difficulty
            every { getBasePoints() } returns q.basePoints
            every { getRootQuestionId() } returns q.rootQuestionId
            every { getIsActive() } returns q.isActive
        }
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
        every { projection.getPassingScore() } returns null
        every { projection.getExamType() } returns ExamType.ONLINE
        every { projection.getResultsPublishedAt() } returns null
        every { projection.getShuffleQuestions() } returns true
        every { projection.getShowQuestionPoints() } returns false
        every { projection.getStartAt() } returns now.minusSeconds(60)
        every { projection.getEndAt() } returns now.plusSeconds(3600)
        every { projection.getDurationMinutes() } returns null
        every { projection.getResourceUrl() } returns null
        every { projection.getResourceLabel() } returns null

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
        every { topicRepository.findByIdInAndLevelId(listOf(5L), 1L) } returns listOf(topic)
        every { bankRepository.findActivePoolCandidatesByLevelId(1L) } returns listOf(poolCandidateProjection(bankQ))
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
                    CreateBlueprintRuleRequest(5L, emptyList(), QuestionType.TRUE_FALSE, QuestionDifficulty.EASY, 1, 1)
                ),
                pinnedQuestions = emptyList(),
                blockedUserIds = emptyList(),
                minAttendancePercentage = null,
                attendanceEventIds = emptyList(),
                durationMinutes = null,
                resourceUrl = null,
                resourceLabel = null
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
                    pinnedQuestions = emptyList(),
                    blockedUserIds = emptyList(),
                    minAttendancePercentage = null,
                    attendanceEventIds = emptyList(),
                    durationMinutes = null,
                    resourceUrl = null,
                    resourceLabel = null
                )
            )
        }
    }

    @Test
    fun `getExamDetail returns exam with blueprint rules and pinned questions`() {
        val level = DeaconsSchoolLevel(1L, "Level 1")
        val year = DeaconsSchoolYear(2L, "Year 1")
        val topic = QuestionTopic(5L, level, "طقس")
        val creator = UserTestHelper.adminUser()
        val now = Instant.now()
        val exam = Exam(
            id = 50L,
            title = "Detail Exam",
            description = "Desc",
            level = level,
            defaultTopic = topic,
            targetYears = setOf(year),
            totalScore = BigDecimal("30.00"),
            shuffleQuestions = true,
            startAt = now.minusSeconds(60),
            endAt = now.plusSeconds(3600),
            createdBy = creator
        )
        val rule = ExamBlueprintRule(
            id = 11L,
            exam = exam,
            topic = topic,
            lessons = emptySet(),
            questionType = QuestionType.TRUE_FALSE,
            difficulty = QuestionDifficulty.EASY,
            questionCount = 2,
            displayOrder = 1
        )
        val pinnedQ = QuestionBank(
            id = 200L,
            level = level,
            topic = topic,
            questionType = QuestionType.SHORT_ANSWER,
            difficulty = QuestionDifficulty.MEDIUM,
            questionText = "Pinned?",
            isAutoGraded = true,
            createdBy = creator
        )
        val pinned = ExamPinnedQuestion(
            id = 21L,
            exam = exam,
            question = pinnedQ,
            displayOrder = 2
        )

        every { examRepository.findDetailedById(50L) } returns exam
        every { blueprintRuleRepository.findByExamIdOrderByDisplayOrderAsc(50L) } returns listOf(rule)
        every { pinnedQuestionRepository.findByExamIdOrderByDisplayOrderAsc(50L) } returns listOf(pinned)

        val detail = adminExamService.getExamDetail(50L)

        assertThat(detail.id).isEqualTo(50L)
        assertThat(detail.title).isEqualTo("Detail Exam")
        assertThat(detail.targetYearIds).containsExactly(2L)
        assertThat(detail.blueprintRules).hasSize(1)
        assertThat(detail.pinnedQuestions).hasSize(1)
        assertThat(detail.pinnedQuestions[0].questionId).isEqualTo(200L)
    }

    @Test
    fun `getExamDetail throws ExamNotFoundException when exam missing`() {
        every { examRepository.findDetailedById(999L) } returns null

        assertThrows<ExamNotFoundException> {
            adminExamService.getExamDetail(999L)
        }
    }

    @Test
    fun `updateExam replaces blueprint rules and pinned questions`() {
        val level = DeaconsSchoolLevel(1L, "Level 1")
        val year = DeaconsSchoolYear(2L, "Year 1")
        val topic = QuestionTopic(5L, level, "طقس")
        val creator = UserTestHelper.adminUser()
        val now = Instant.now()
        val existingExam = Exam(
            id = 77L,
            title = "Old Title",
            description = null,
            level = level,
            defaultTopic = null,
            targetYears = setOf(year),
            totalScore = BigDecimal("20.00"),
            shuffleQuestions = false,
            startAt = now.minusSeconds(60),
            endAt = now.plusSeconds(3600),
            createdBy = creator
        )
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

        every { examRepository.existsById(77L) } returns true
        every { examRepository.findDetailedById(77L) } returns existingExam
        every { levelRepository.existsById(1L) } returns true
        every { yearRepository.findAllById(listOf(2L)) } returns listOf(year)
        every { yearRepository.getReferenceById(2L) } returns year
        every { topicRepository.findByIdInAndLevelId(listOf(5L), 1L) } returns listOf(topic)
        every { topicRepository.getReferenceById(5L) } returns topic
        every { bankRepository.findActivePoolCandidatesByLevelId(1L) } returns listOf(poolCandidateProjection(bankQ))
        justRun { blueprintRuleRepository.deleteLessonLinksByExamId(77L) }
        justRun { blueprintRuleRepository.deleteByExamId(77L) }
        justRun { pinnedQuestionRepository.deleteByExamId(77L) }
        every { examRepository.save(any()) } answers { firstArg() }
        every { blueprintRuleRepository.saveAll(any<List<ExamBlueprintRule>>()) } answers {
            firstArg<List<ExamBlueprintRule>>().mapIndexed { idx, r -> r.copy(id = idx + 10L) }
        }

        val updated = adminExamService.updateExam(
            examId = 77L,
            request = CreateExamRequest(
                levelId = 1L,
                defaultTopicId = 5L,
                targetYearIds = listOf(2L),
                title = "Updated Title",
                description = "Updated Desc",
                totalScore = BigDecimal("50.00"),
                shuffleQuestions = true,
                startAt = now.minusSeconds(30),
                endAt = now.plusSeconds(7200),
                blueprintRules = listOf(
                    CreateBlueprintRuleRequest(5L, emptyList(), QuestionType.TRUE_FALSE, QuestionDifficulty.EASY, 1, 1)
                ),
                pinnedQuestions = emptyList(),
                blockedUserIds = emptyList(),
                minAttendancePercentage = null,
                attendanceEventIds = emptyList(),
                durationMinutes = null,
                resourceUrl = null,
                resourceLabel = null
            )
        )

        assertThat(updated.id).isEqualTo(77L)
        assertThat(updated.title).isEqualTo("Updated Title")
        assertThat(updated.description).isEqualTo("Updated Desc")
        assertThat(updated.totalScore).isEquivalentAccordingToCompareTo(BigDecimal("50.00"))
        assertThat(updated.shuffleQuestions).isTrue()
        assertThat(updated.blueprintRules).hasSize(1)
        verify(exactly = 1) { blueprintRuleRepository.deleteLessonLinksByExamId(77L) }
        verify(exactly = 1) { blueprintRuleRepository.deleteByExamId(77L) }
        verify(exactly = 1) { pinnedQuestionRepository.deleteByExamId(77L) }
    }

    @Test
    fun `previewExamAsStudent samples questions without saving ExamAttempt`() {
        val level = DeaconsSchoolLevel(1L, "Level 1")
        val year = DeaconsSchoolYear(2L, "Year 1")
        val topic = QuestionTopic(5L, level, "طقس")
        val creator = UserTestHelper.adminUser()
        val now = Instant.now()
        val exam = Exam(
            id = 88L,
            title = "Preview Exam",
            description = "Preview Desc",
            level = level,
            defaultTopic = topic,
            targetYears = setOf(year),
            totalScore = BigDecimal("10.00"),
            shuffleQuestions = false,
            startAt = now.minusSeconds(60),
            endAt = now.plusSeconds(3600),
            createdBy = creator
        )
        val mcqQuestion = QuestionBank(
            id = 301L,
            level = level,
            topic = topic,
            questionType = QuestionType.MULTIPLE_CHOICE_SINGLE,
            difficulty = QuestionDifficulty.EASY,
            questionText = "Pick one",
            isAutoGraded = true,
            shuffleOptions = false,
            createdBy = creator
        )
        val audioQuestion = QuestionBank(
            id = 302L,
            level = level,
            topic = topic,
            questionType = QuestionType.AUDIO_RECORDING,
            difficulty = QuestionDifficulty.EASY,
            questionText = "Recite",
            isAutoGraded = false,
            createdBy = creator
        )
        val pinnedMcq = ExamPinnedQuestion(id = 1L, exam = exam, question = mcqQuestion, displayOrder = 1)
        val pinnedAudio = ExamPinnedQuestion(id = 2L, exam = exam, question = audioQuestion, displayOrder = 2)
        val option1 = QuestionBankOption(id = 11L, question = mcqQuestion, optionText = "Opt A", isCorrect = true, displayOrder = 1)

        every { examRepository.findDetailedById(88L) } returns exam
        every { blueprintRuleRepository.findByExamIdOrderByDisplayOrderAsc(88L) } returns emptyList()
        every { pinnedQuestionRepository.findByExamIdOrderByDisplayOrderAsc(88L) } returns listOf(pinnedMcq, pinnedAudio)
        every { bankRepository.findActivePoolCandidatesByLevelId(1L) } returns listOf(
            poolCandidateProjection(mcqQuestion),
            poolCandidateProjection(audioQuestion)
        )
        every { bankRepository.findWithTopicByIdIn(listOf(301L)) } returns listOf(mcqQuestion)
        every { optionRepository.findByQuestionIdInOrderByQuestionIdAscDisplayOrderAsc(listOf(301L)) } returns listOf(option1)

        val preview = adminExamService.previewExamAsStudent(88L, "KIDS")

        assertThat(preview.id).isEqualTo(88L)
        assertThat(preview.title).isEqualTo("Preview Exam")
        assertThat(preview.questions).hasSize(1)
        assertThat(preview.questions[0].id).isEqualTo(301L)
        assertThat(preview.questions[0].options).hasSize(1)
        assertThat(preview.questions[0].options[0].optionText).isEqualTo("Opt A")
        verify(exactly = 0) { attemptRepository.save(any()) }
    }

    @Test
    fun `gradeSubmission rejects duplicate answerIds, scale greater than 2, and archived attempts`() {
        val level = DeaconsSchoolLevel(1L, "L1")
        val year = DeaconsSchoolYear(1L, "Y1")
        val admin = UserTestHelper.adminUser()
        val student = UserTestHelper.adminUser()
        val now = Instant.now()
        val exam = Exam(10L, "Exam", null, level, null, setOf(year), BigDecimal("20.00"), false, now.minusSeconds(60), now.plusSeconds(3600), now, admin)
        val archivedAttempt = ExamAttempt(
            id = UUID.randomUUID(),
            exam = exam,
            user = student,
            attemptStatus = ExamAttemptStatus.SUBMITTED,
            rawBasePointsSum = BigDecimal.ONE,
            maxPossibleScore = BigDecimal("20.00"),
            archivedAt = now
        )
        every { attemptRepository.findDetailedByIdAndExamId(archivedAttempt.id, 10L) } returns archivedAttempt

        assertThrows<ExamValidationException> {
            adminExamService.gradeSubmission(
                admin.id,
                10L,
                archivedAttempt.id,
                GradeSubmissionRequest(listOf(GradeAnswerRequest(1L, BigDecimal("5.00"), null)))
            )
        }

        val activeAttempt = archivedAttempt.copy(id = UUID.randomUUID(), archivedAt = null)
        val q1 = QuestionBank(1L, level, null, null, QuestionType.ESSAY, QuestionDifficulty.EASY, "Q1", isAutoGraded = false, createdBy = admin)
        val aq1 = ExamAttemptQuestion(1L, activeAttempt, q1, 1, BigDecimal.ONE, BigDecimal("10.00"), 1L, true)
        val ans1 = ExamAnswer(100L, activeAttempt, aq1, q1, answerText = "A", gradingStatus = AnswerGradingStatus.PENDING_MANUAL_REVIEW)

        every { attemptRepository.findDetailedByIdAndExamId(activeAttempt.id, 10L) } returns activeAttempt
        every { answerRepository.findByAttemptIdOrderByAttemptQuestionQuestionOrderAsc(activeAttempt.id) } returns listOf(ans1)

        assertThrows<ExamValidationException> {
            adminExamService.gradeSubmission(
                admin.id,
                10L,
                activeAttempt.id,
                GradeSubmissionRequest(
                    listOf(
                        GradeAnswerRequest(100L, BigDecimal("5.00"), null),
                        GradeAnswerRequest(100L, BigDecimal("6.00"), null)
                    )
                )
            )
        }

        assertThrows<ExamValidationException> {
            adminExamService.gradeSubmission(
                admin.id,
                10L,
                activeAttempt.id,
                GradeSubmissionRequest(listOf(GradeAnswerRequest(100L, BigDecimal("5.123"), null)))
            )
        }
    }

    @Test
    fun `gradeSubmission sets isCorrect only on full marks, uses getReferenceById, and logs MANUAL_GRADE`() {
        val level = DeaconsSchoolLevel(1L, "L1")
        val year = DeaconsSchoolYear(1L, "Y1")
        val admin = UserTestHelper.adminUser()
        val student = UserTestHelper.adminUser()
        val now = Instant.now()
        val exam = Exam(10L, "Exam", null, level, null, setOf(year), BigDecimal("20.00"), false, now.minusSeconds(60), now.plusSeconds(3600), now, admin)
        val attempt = ExamAttempt(
            id = UUID.randomUUID(),
            exam = exam,
            user = student,
            attemptStatus = ExamAttemptStatus.SUBMITTED,
            gradingStatus = SubmissionGradingStatus.FULLY_GRADED,
            rawBasePointsSum = BigDecimal("2.00"),
            maxPossibleScore = BigDecimal("20.00"),
            totalScore = BigDecimal("10.00")
        )
        val q1 = QuestionBank(1L, level, null, null, QuestionType.ESSAY, QuestionDifficulty.EASY, "Q1", isAutoGraded = false, createdBy = admin)
        val aq1 = ExamAttemptQuestion(1L, attempt, q1, 1, BigDecimal.ONE, BigDecimal("10.00"), 1L, true)
        val ans1 = ExamAnswer(100L, attempt, aq1, q1, answerText = "A", gradingStatus = AnswerGradingStatus.MANUALLY_GRADED, earnedPoints = BigDecimal("10.00"), isCorrect = true)

        every { attemptRepository.findDetailedByIdAndExamId(attempt.id, 10L) } returns attempt
        every { answerRepository.findByAttemptIdOrderByAttemptQuestionQuestionOrderAsc(attempt.id) } returns listOf(ans1)
        every { answerRepository.saveAll(any<Collection<ExamAnswer>>()) } answers { firstArg<Collection<ExamAnswer>>().toList() }
        every { userRepository.getReferenceById(admin.id) } returns admin
        every { attemptRepository.save(any()) } answers { firstArg() }
        every { gradingLogRepository.save(any()) } answers { firstArg<ExamGradingLog>().copy(id = 1L) }
        every { gradingLogItemRepository.saveAll(any<List<ExamGradingLogItem>>()) } answers { firstArg() }
        every { optionRepository.findByQuestionIdInOrderByQuestionIdAscDisplayOrderAsc(listOf(1L)) } returns emptyList()
        every { acceptedAnswerRepository.findByQuestionIdInOrderByQuestionIdAscBlankIndexAscIdAsc(listOf(1L)) } returns emptyList()
        every { answerSelectionRepository.findByAnswerIdInOrderByIdAsc(listOf(100L)) } returns emptyList()

        val result = adminExamService.gradeSubmission(
            admin.id,
            10L,
            attempt.id,
            GradeSubmissionRequest(listOf(GradeAnswerRequest(100L, BigDecimal("7.50"), "Partial")))
        )

        assertThat(result.answers[0].isCorrect).isFalse()
        assertThat(result.answers[0].earnedPoints).isEquivalentAccordingToCompareTo(BigDecimal("7.50"))
        assertThat(result.totalScore).isEquivalentAccordingToCompareTo(BigDecimal("7.50"))
        verify(exactly = 1) { userRepository.getReferenceById(admin.id) }
        verify(exactly = 1) { gradingLogRepository.save(match { it.actionType == GradingActionType.MANUAL_GRADE }) }
        verify(exactly = 1) { gradingLogItemRepository.saveAll(any<List<ExamGradingLogItem>>()) }
    }

    @Test
    fun `updateAttemptMaxScore redistributes scaledPoints and rescales earnedPoints proportionally`() {
        val level = DeaconsSchoolLevel(1L, "L1")
        val year = DeaconsSchoolYear(1L, "Y1")
        val admin = UserTestHelper.adminUser()
        val student = UserTestHelper.adminUser()
        val now = Instant.now()
        val exam = Exam(10L, "Exam", null, level, null, setOf(year), BigDecimal("20.00"), false, now.minusSeconds(60), now.plusSeconds(3600), now, admin)
        val attempt = ExamAttempt(
            id = UUID.randomUUID(),
            exam = exam,
            user = student,
            attemptStatus = ExamAttemptStatus.SUBMITTED,
            gradingStatus = SubmissionGradingStatus.AUTO_GRADED,
            rawBasePointsSum = BigDecimal("2.00"),
            maxPossibleScore = BigDecimal("20.00"),
            autoGradedScore = BigDecimal("15.00"),
            totalScore = BigDecimal("15.00")
        )
        val q1 = QuestionBank(1L, level, null, null, QuestionType.TRUE_FALSE, QuestionDifficulty.EASY, "Q1", isAutoGraded = true, correctBoolean = true, createdBy = admin)
        val q2 = QuestionBank(2L, level, null, null, QuestionType.TRUE_FALSE, QuestionDifficulty.EASY, "Q2", isAutoGraded = true, correctBoolean = true, createdBy = admin)
        val aq1 = ExamAttemptQuestion(1L, attempt, q1, 1, BigDecimal.ONE, BigDecimal("10.00"), 1L, true)
        val aq2 = ExamAttemptQuestion(2L, attempt, q2, 2, BigDecimal.ONE, BigDecimal("10.00"), 2L, true)
        val ans1 = ExamAnswer(100L, attempt, aq1, q1, selectedBoolean = true, gradingStatus = AnswerGradingStatus.AUTO_GRADED, isCorrect = true, earnedPoints = BigDecimal("10.00"))
        val ans2 = ExamAnswer(101L, attempt, aq2, q2, selectedBoolean = false, gradingStatus = AnswerGradingStatus.AUTO_GRADED, isCorrect = false, earnedPoints = BigDecimal("5.00"))

        every { attemptRepository.findDetailedByIdAndExamId(attempt.id, 10L) } returns attempt
        every { attemptQuestionRepository.findByAttemptIdOrderByQuestionOrderAsc(attempt.id) } returns listOf(aq1, aq2)
        every { answerRepository.findByAttemptIdOrderByAttemptQuestionQuestionOrderAsc(attempt.id) } returns listOf(ans1, ans2)
        every { attemptQuestionRepository.saveAll(any<List<ExamAttemptQuestion>>()) } answers { firstArg() }
        every { answerRepository.saveAll(any<List<ExamAnswer>>()) } answers { firstArg() }
        every { userRepository.getReferenceById(admin.id) } returns admin
        every { attemptRepository.save(any()) } answers { firstArg() }
        every { gradingLogRepository.save(any()) } answers { firstArg<ExamGradingLog>().copy(id = 1L) }
        every { gradingLogItemRepository.saveAll(any<List<ExamGradingLogItem>>()) } answers { firstArg() }
        every { optionRepository.findByQuestionIdInOrderByQuestionIdAscDisplayOrderAsc(listOf(1L, 2L)) } returns emptyList()
        every { acceptedAnswerRepository.findByQuestionIdInOrderByQuestionIdAscBlankIndexAscIdAsc(listOf(1L, 2L)) } returns emptyList()
        every { answerSelectionRepository.findByAnswerIdInOrderByIdAsc(listOf(100L, 101L)) } returns emptyList()

        val result = adminExamService.updateAttemptMaxScore(
            admin.id,
            10L,
            attempt.id,
            UpdateAttemptMaxScoreRequest(BigDecimal("30.00"))
        )

        assertThat(result.maxPossibleScore).isEquivalentAccordingToCompareTo(BigDecimal("30.00"))
        assertThat(result.answers[0].maxPoints).isEquivalentAccordingToCompareTo(BigDecimal("15.00"))
        assertThat(result.answers[0].earnedPoints).isEquivalentAccordingToCompareTo(BigDecimal("15.00"))
        assertThat(result.answers[0].isCorrect).isTrue()
        assertThat(result.answers[1].earnedPoints).isEquivalentAccordingToCompareTo(BigDecimal("7.50"))
        assertThat(result.answers[1].isCorrect).isFalse()
        assertThat(result.totalScore).isEquivalentAccordingToCompareTo(BigDecimal("22.50"))
        verify(exactly = 1) { gradingLogRepository.save(match { it.actionType == GradingActionType.MAX_SCORE_RESCALED }) }
    }
}
