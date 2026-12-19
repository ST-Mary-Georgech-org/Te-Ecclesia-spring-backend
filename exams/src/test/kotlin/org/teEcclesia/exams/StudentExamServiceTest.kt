package org.teEcclesia.exams

import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.mock.web.MockMultipartFile
import org.springframework.transaction.support.TransactionOperations
import org.teEcclesia.exams.api.dto.request.SubmitAnswerRequest
import org.teEcclesia.exams.api.dto.request.SubmitExamRequest
import org.teEcclesia.exams.engine.ExamAttemptSampler
import org.teEcclesia.exams.engine.ExamAutoGrader
import org.teEcclesia.exams.engine.ExamBlockEvaluator
import org.teEcclesia.exams.engine.ExamDeadlineResolver
import org.teEcclesia.exams.engine.ExamQuestionResponseMapper
import org.teEcclesia.exams.engine.TextNormalizer
import org.teEcclesia.exams.entity.Exam
import org.teEcclesia.exams.entity.ExamAnswer
import org.teEcclesia.exams.entity.ExamAttempt
import org.teEcclesia.exams.entity.ExamAttemptQuestion
import org.teEcclesia.exams.entity.ExamGradingLog
import org.teEcclesia.exams.entity.ExamGradingLogItem
import org.teEcclesia.exams.entity.ExamPinnedQuestion
import org.teEcclesia.exams.entity.QuestionBank
import org.teEcclesia.exams.entity.UserTestHelper
import org.teEcclesia.exams.entity.enums.AnswerGradingStatus
import org.teEcclesia.exams.entity.enums.ExamAttemptStatus
import org.teEcclesia.exams.entity.enums.ExamSubmissionReason
import org.teEcclesia.exams.entity.enums.GradingActionType
import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType
import org.teEcclesia.exams.entity.enums.SubmissionGradingStatus
import org.teEcclesia.exams.exception.ExamAlreadySubmittedException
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
import org.teEcclesia.exams.repository.projection.QuestionPoolCandidateProjection
import org.teEcclesia.exams.service.StudentExamService
import org.teEcclesia.identity.attendance.repository.EventAttendeeRepository
import org.teEcclesia.identity.entity.DeaconsSchoolRecord
import org.teEcclesia.identity.entity.User
import org.teEcclesia.identity.entity.enums.DeaconsSchoolStatus
import org.teEcclesia.identity.entity.enums.UserRole
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolLevel
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolYear
import org.teEcclesia.identity.repository.UserRepository
import org.teEcclesia.storage.service.ExamMediaCategory
import org.teEcclesia.storage.service.StoredExamMedia
import java.math.BigDecimal
import java.time.Instant
import java.util.Optional
import java.util.UUID

class StudentExamServiceTest {

    private val examRepository: ExamRepository = mockk()
    private val blueprintRuleRepository: ExamBlueprintRuleRepository = mockk()
    private val pinnedQuestionRepository: ExamPinnedQuestionRepository = mockk()
    private val blockedUserRepository: ExamBlockedUserRepository = mockk()
    private val attendanceEventRepository: ExamAttendanceEventRepository = mockk()
    private val eventAttendeeRepository: EventAttendeeRepository = mockk()
    private val blockEvaluator = ExamBlockEvaluator()
    private val attemptRepository: ExamAttemptRepository = mockk()
    private val attemptQuestionRepository: ExamAttemptQuestionRepository = mockk()
    private val answerRepository: ExamAnswerRepository = mockk()
    private val answerSelectionRepository: ExamAnswerSelectionRepository = mockk()
    private val gradingLogRepository: ExamGradingLogRepository = mockk()
    private val gradingLogItemRepository: ExamGradingLogItemRepository = mockk()
    private val bankRepository: QuestionBankRepository = mockk()
    private val optionRepository: QuestionBankOptionRepository = mockk()
    private val acceptedAnswerRepository: QuestionBankAcceptedAnswerRepository = mockk()
    private val userRepository: UserRepository = mockk()
    private val textNormalizer = TextNormalizer()
    private val sampler = ExamAttemptSampler()
    private val autoGrader = ExamAutoGrader(textNormalizer)
    private val examMediaStorageService = ExamMediaTestHelper.mockStorageService("http://cdn.test")
    private val questionResponseMapper = ExamQuestionResponseMapper(optionRepository, examMediaStorageService, textNormalizer)

    private lateinit var studentExamService: StudentExamService

    @BeforeEach
    fun setUp() {
        every { blockedUserRepository.existsByExamIdAndUserId(any(), any()) } returns false
        every { attendanceEventRepository.findEventIdsByExamId(any()) } returns emptyList()
        studentExamService = StudentExamService(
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
            questionBankRepository = bankRepository,
            questionBankOptionRepository = optionRepository,
            questionBankAcceptedAnswerRepository = acceptedAnswerRepository,
            userRepository = userRepository,
            eventAttendeeRepository = eventAttendeeRepository,
            examBlockEvaluator = blockEvaluator,
            examDeadlineResolver = ExamDeadlineResolver(),
            examAttemptSampler = sampler,
            examAutoGrader = autoGrader,
            examQuestionResponseMapper = questionResponseMapper,
            examMediaStorageService = examMediaStorageService,
            textNormalizer = textNormalizer,
            transactionOperations = TransactionOperations.withoutTransaction()
        )
    }

    private fun createStudent(level: DeaconsSchoolLevel, year: DeaconsSchoolYear): User {
        val base = UserTestHelper.adminUser().copy(
            role = UserRole.MAKHDOOM,
            deaconsSchoolLevel = level,
            deaconsSchoolYear = year
        )
        return base.copy(
            deaconsSchoolRecords = mutableListOf(
                DeaconsSchoolRecord(
                    id = 1L,
                    user = base,
                    academicYear = 2026,
                    enrolled = true,
                    paid = true,
                    paidAmount = BigDecimal("100.00"),
                    status = DeaconsSchoolStatus.COMPLETED
                )
            )
        )
    }

    @Test
    fun `getExamDetailsForSolving throws ExamAlreadySubmittedException if already submitted`() {
        val level = DeaconsSchoolLevel(1L, "L1")
        val year = DeaconsSchoolYear(1L, "Y1")
        val student = createStudent(level, year)
        val now = Instant.now()
        val exam = Exam(10L, "Exam", null, level, null, setOf(year), BigDecimal("40.00"), false, now.minusSeconds(60), now.plusSeconds(3600), now, student)
        val attempt = ExamAttempt(UUID.randomUUID(), exam, student, ExamAttemptStatus.SUBMITTED, rawBasePointsSum = BigDecimal.ONE, maxPossibleScore = BigDecimal("40.00"))

        every { examRepository.findDetailedById(10L) } returns exam
        every { userRepository.findById(student.id) } returns Optional.of(student)
        every { attemptRepository.findByExamIdAndUserIdAndArchivedAtIsNull(10L, student.id) } returns attempt

        assertThrows<ExamAlreadySubmittedException> {
            studentExamService.getExamDetailsForSolving(student.id, 10L, "ADULTS")
        }
    }

    @Test
    fun `getExamDetailsForSolving recovers from DataIntegrityViolationException on concurrent creation`() {
        val level = DeaconsSchoolLevel(1L, "L1")
        val year = DeaconsSchoolYear(1L, "Y1")
        val student = createStudent(level, year)
        val now = Instant.now()
        val exam = Exam(10L, "Exam", null, level, null, setOf(year), BigDecimal("10.00"), false, now.minusSeconds(60), now.plusSeconds(3600), now, student)
        val q1 = QuestionBank(1L, level, null, null, QuestionType.TRUE_FALSE, QuestionDifficulty.EASY, "Q1", isAutoGraded = true, correctBoolean = true, createdBy = student)
        val winnerAttempt = ExamAttempt(UUID.randomUUID(), exam, student, ExamAttemptStatus.IN_PROGRESS, rawBasePointsSum = BigDecimal.ONE, maxPossibleScore = BigDecimal("10.00"))
        val aq1 = ExamAttemptQuestion(1L, winnerAttempt, q1, 1, BigDecimal.ONE, BigDecimal("10.00"), 1L, true)

        val candidate = mockk<QuestionPoolCandidateProjection> {
            every { getId() } returns q1.id
            every { getLevelId() } returns q1.level.id
            every { getTopicId() } returns q1.topic?.id
            every { getLessonId() } returns q1.lesson?.id
            every { getQuestionType() } returns q1.questionType
            every { getDifficulty() } returns q1.difficulty
            every { getBasePoints() } returns q1.basePoints
            every { getRootQuestionId() } returns q1.rootQuestionId
            every { getIsActive() } returns q1.isActive
        }

        every { examRepository.findDetailedById(10L) } returns exam
        every { userRepository.findById(student.id) } returns Optional.of(student)
        every { userRepository.getReferenceById(student.id) } returns student
        every { attemptRepository.findByExamIdAndUserIdAndArchivedAtIsNull(10L, student.id) } returnsMany listOf(null, winnerAttempt)
        every { blueprintRuleRepository.findByExamIdOrderByDisplayOrderAsc(10L) } returns emptyList()
        every { pinnedQuestionRepository.findByExamIdOrderByDisplayOrderAsc(10L) } returns listOf(
            ExamPinnedQuestion(1L, exam, q1, 1)
        )
        every { bankRepository.findActivePoolCandidatesByLevelId(1L) } returns listOf(candidate)
        every { bankRepository.findWithTopicByIdIn(listOf(1L)) } returns listOf(q1)
        every { attemptQuestionRepository.findSeenRootQuestionIdsByUserAndLevel(student.id, 1L) } returns emptySet()
        every { attemptRepository.saveAndFlush(any()) } throws DataIntegrityViolationException("duplicate")
        every { attemptQuestionRepository.findByAttemptIdOrderByQuestionOrderAsc(winnerAttempt.id) } returns listOf(aq1)
        every { optionRepository.findByQuestionIdInOrderByQuestionIdAscDisplayOrderAsc(listOf(1L)) } returns emptyList()

        val response = studentExamService.getExamDetailsForSolving(student.id, 10L, "ADULTS")

        assertThat(response.attemptId).isEqualTo(winnerAttempt.id)
        assertThat(response.questions).hasSize(1)
    }

    @Test
    fun `uploadAnswerMedia passes allowedExtensionsOverride for FILE_UPLOAD question`() {
        val level = DeaconsSchoolLevel(1L, "L1")
        val year = DeaconsSchoolYear(1L, "Y1")
        val student = createStudent(level, year)
        val now = Instant.now()
        val exam = Exam(10L, "Exam", null, level, null, setOf(year), BigDecimal("10.00"), false, now.minusSeconds(60), now.plusSeconds(3600), now, student)
        val attempt = ExamAttempt(UUID.randomUUID(), exam, student, ExamAttemptStatus.IN_PROGRESS, rawBasePointsSum = BigDecimal.ONE, maxPossibleScore = BigDecimal("10.00"))
        val q1 = QuestionBank(1L, level, null, null, QuestionType.FILE_UPLOAD, QuestionDifficulty.EASY, "Upload PDF", isAutoGraded = false, allowedFileTypes = "PDF", createdBy = student)
        val aq1 = ExamAttemptQuestion(1L, attempt, q1, 1, BigDecimal.ONE, BigDecimal("10.00"), 1L, true)
        val file = MockMultipartFile("file", "answer.pdf", "application/pdf", byteArrayOf(1, 2, 3))

        every { examRepository.findDetailedById(10L) } returns exam
        every { userRepository.findById(student.id) } returns Optional.of(student)
        every { attemptRepository.findByExamIdAndUserIdAndArchivedAtIsNull(10L, student.id) } returns attempt
        every { attemptQuestionRepository.findByAttemptIdAndQuestionId(attempt.id, 1L) } returns aq1
        every {
            examMediaStorageService.uploadExamMedia(
                file = file,
                category = ExamMediaCategory.STUDENT_FILE,
                folderName = "exams/10/submissions/${student.id}",
                fileName = any(),
                allowedExtensionsOverride = setOf("pdf")
            )
        } returns StoredExamMedia("exams/10/submissions/${student.id}/q-1-abc.pdf", "answer.pdf", "application/pdf", 3L)

        val response = studentExamService.uploadAnswerMedia(student.id, 10L, 1L, file)

        assertThat(response.relativePath).endsWith(".pdf")
        verify(exactly = 1) {
            examMediaStorageService.uploadExamMedia(
                file = file,
                category = ExamMediaCategory.STUDENT_FILE,
                folderName = "exams/10/submissions/${student.id}",
                fileName = any(),
                allowedExtensionsOverride = setOf("pdf")
            )
        }
    }

    @Test
    fun `submitExam rejects duplicate or missing attempt question ids`() {
        val level = DeaconsSchoolLevel(1L, "L1")
        val year = DeaconsSchoolYear(1L, "Y1")
        val student = createStudent(level, year)
        val now = Instant.now()
        val exam = Exam(10L, "Exam", null, level, null, setOf(year), BigDecimal("20.00"), false, now.minusSeconds(60), now.plusSeconds(3600), now, student)
        val attempt = ExamAttempt(UUID.randomUUID(), exam, student, ExamAttemptStatus.IN_PROGRESS, rawBasePointsSum = BigDecimal("2.00"), maxPossibleScore = BigDecimal("20.00"))
        val q1 = QuestionBank(1L, level, null, null, QuestionType.ESSAY, QuestionDifficulty.EASY, "Q1", createdBy = student)
        val q2 = QuestionBank(2L, level, null, null, QuestionType.ESSAY, QuestionDifficulty.EASY, "Q2", createdBy = student)
        val aq1 = ExamAttemptQuestion(1L, attempt, q1, 1, BigDecimal.ONE, BigDecimal("10.00"), 1L, false)
        val aq2 = ExamAttemptQuestion(2L, attempt, q2, 2, BigDecimal.ONE, BigDecimal("10.00"), 2L, false)

        every { examRepository.findDetailedById(10L) } returns exam
        every { userRepository.findById(student.id) } returns Optional.of(student)
        every { attemptRepository.findActiveByExamIdAndUserIdForUpdate(10L, student.id) } returns attempt
        every { attemptQuestionRepository.findByAttemptIdOrderByQuestionOrderAsc(attempt.id) } returns listOf(aq1, aq2)

        assertThrows<ExamValidationException> {
            studentExamService.submitExam(
                student.id,
                10L,
                SubmitExamRequest(
                    answers = listOf(
                        SubmitAnswerRequest(1L, "Ans", null, null, null, null, null, null, null, null, null, null),
                        SubmitAnswerRequest(1L, "Dup", null, null, null, null, null, null, null, null, null, null)
                    ),
                    submissionReason = ExamSubmissionReason.NORMAL,
                    submittedAt = null,
                    resourceLinkOpenedAt = null,
                    resourceLinkCopiedAt = null
                )
            )
        }
    }

    @Test
    fun `submitExam with forcedSubmit grades missing answers as zero and records AUTO_GRADED log`() {
        val level = DeaconsSchoolLevel(1L, "L1")
        val year = DeaconsSchoolYear(1L, "Y1")
        val student = createStudent(level, year)
        val now = Instant.now()
        val exam = Exam(10L, "Exam", null, level, null, setOf(year), BigDecimal("20.00"), false, now.minusSeconds(60), now.plusSeconds(3600), now, student)
        val attempt = ExamAttempt(UUID.randomUUID(), exam, student, ExamAttemptStatus.IN_PROGRESS, rawBasePointsSum = BigDecimal("2.00"), maxPossibleScore = BigDecimal("20.00"))
        val q1 = QuestionBank(1L, level, null, null, QuestionType.TRUE_FALSE, QuestionDifficulty.EASY, "Q1", isAutoGraded = true, correctBoolean = true, createdBy = student)
        val q2 = QuestionBank(2L, level, null, null, QuestionType.ESSAY, QuestionDifficulty.EASY, "Q2", isAutoGraded = false, createdBy = student)
        val aq1 = ExamAttemptQuestion(1L, attempt, q1, 1, BigDecimal.ONE, BigDecimal("10.00"), 1L, false)
        val aq2 = ExamAttemptQuestion(2L, attempt, q2, 2, BigDecimal.ONE, BigDecimal("10.00"), 2L, false)

        every { examRepository.findDetailedById(10L) } returns exam
        every { userRepository.findById(student.id) } returns Optional.of(student)
        every { attemptRepository.findActiveByExamIdAndUserIdForUpdate(10L, student.id) } returns attempt
        every { attemptQuestionRepository.findByAttemptIdOrderByQuestionOrderAsc(attempt.id) } returns listOf(aq1, aq2)
        every { optionRepository.findByQuestionIdInOrderByQuestionIdAscDisplayOrderAsc(listOf(1L, 2L)) } returns emptyList()
        every { acceptedAnswerRepository.findByQuestionIdInOrderByQuestionIdAscBlankIndexAscIdAsc(listOf(1L, 2L)) } returns emptyList()

        val savedAnswersSlot = slot<List<ExamAnswer>>()
        every { answerRepository.saveAll(capture(savedAnswersSlot)) } answers {
            savedAnswersSlot.captured.mapIndexed { idx, ans -> ans.copy(id = idx + 100L) }
        }
        val savedAttemptSlot = slot<ExamAttempt>()
        every { attemptRepository.save(capture(savedAttemptSlot)) } answers { savedAttemptSlot.captured }
        val savedLogSlot = slot<ExamGradingLog>()
        every { gradingLogRepository.save(capture(savedLogSlot)) } answers { savedLogSlot.captured.copy(id = 1L) }
        val savedLogItemsSlot = slot<List<ExamGradingLogItem>>()
        every { gradingLogItemRepository.saveAll(capture(savedLogItemsSlot)) } answers { savedLogItemsSlot.captured }

        val response = studentExamService.submitExam(
            student.id,
            10L,
            SubmitExamRequest(
                answers = listOf(
                    SubmitAnswerRequest(1L, null, true, null, null, null, null, null, null, null, null, null)
                ),
                submissionReason = ExamSubmissionReason.REPEATED_BACKGROUNDING,
                submittedAt = null,
                resourceLinkOpenedAt = null,
                resourceLinkCopiedAt = null
            )
        )

        assertThat(response.attemptId).isEqualTo(attempt.id)
        assertThat(savedAnswersSlot.captured).hasSize(2)
        assertThat(savedAnswersSlot.captured[0].earnedPoints).isEquivalentAccordingToCompareTo(BigDecimal("10.00"))
        assertThat(savedAnswersSlot.captured[1].gradingStatus).isEqualTo(AnswerGradingStatus.PENDING_MANUAL_REVIEW)
        assertThat(savedAnswersSlot.captured[1].earnedPoints).isNull()
        assertThat(savedAttemptSlot.captured.gradingStatus).isEqualTo(SubmissionGradingStatus.PENDING_MANUAL_REVIEW)
        assertThat(savedAttemptSlot.captured.autoGradedScore).isEquivalentAccordingToCompareTo(BigDecimal("10.00"))
        assertThat(savedAttemptSlot.captured.totalScore).isNull()
        assertThat(savedAttemptSlot.captured.submissionReason).isEqualTo(ExamSubmissionReason.REPEATED_BACKGROUNDING)
        assertThat(savedLogSlot.captured.actionType).isEqualTo(GradingActionType.AUTO_GRADED)
        assertThat(savedLogItemsSlot.captured).hasSize(1)
    }

    @Test
    fun `submitExam uses client submittedAt clamped to endAt when synced after exam end`() {
        val level = DeaconsSchoolLevel(1L, "L1")
        val year = DeaconsSchoolYear(1L, "Y1")
        val student = createStudent(level, year)
        val now = Instant.now()
        val examEndAt = now.minusSeconds(120)
        val exam = Exam(10L, "Exam", null, level, null, setOf(year), BigDecimal("10.00"), false, now.minusSeconds(3600), examEndAt, now.minusSeconds(3700), student)
        val attempt = ExamAttempt(
            UUID.randomUUID(),
            exam,
            student,
            ExamAttemptStatus.IN_PROGRESS,
            startedAt = now.minusSeconds(1800),
            rawBasePointsSum = BigDecimal("1.00"),
            maxPossibleScore = BigDecimal("10.00")
        )
        val q1 = QuestionBank(1L, level, null, null, QuestionType.TRUE_FALSE, QuestionDifficulty.EASY, "Q1", isAutoGraded = true, correctBoolean = true, createdBy = student)
        val aq1 = ExamAttemptQuestion(1L, attempt, q1, 1, BigDecimal.ONE, BigDecimal("10.00"), 1L, false)

        every { examRepository.findDetailedById(10L) } returns exam
        every { userRepository.findById(student.id) } returns Optional.of(student)
        every { attemptRepository.findActiveByExamIdAndUserIdForUpdate(10L, student.id) } returns attempt
        every { attemptQuestionRepository.findByAttemptIdOrderByQuestionOrderAsc(attempt.id) } returns listOf(aq1)
        every { optionRepository.findByQuestionIdInOrderByQuestionIdAscDisplayOrderAsc(listOf(1L)) } returns emptyList()
        every { acceptedAnswerRepository.findByQuestionIdInOrderByQuestionIdAscBlankIndexAscIdAsc(listOf(1L)) } returns emptyList()

        val savedAnswersSlot = slot<List<ExamAnswer>>()
        every { answerRepository.saveAll(capture(savedAnswersSlot)) } answers {
            savedAnswersSlot.captured.mapIndexed { idx, ans -> ans.copy(id = idx + 100L) }
        }
        val savedAttemptSlot = slot<ExamAttempt>()
        every { attemptRepository.save(capture(savedAttemptSlot)) } answers { savedAttemptSlot.captured }
        val savedLogSlot = slot<ExamGradingLog>()
        every { gradingLogRepository.save(capture(savedLogSlot)) } answers { savedLogSlot.captured.copy(id = 1L) }
        every { gradingLogItemRepository.saveAll(any<List<ExamGradingLogItem>>()) } returns emptyList()

        val clientSubmittedAt = examEndAt.plusSeconds(30)
        val response = studentExamService.submitExam(
            student.id,
            10L,
            SubmitExamRequest(
                answers = listOf(
                    SubmitAnswerRequest(1L, null, true, null, null, null, null, null, null, null, null, null)
                ),
                submissionReason = ExamSubmissionReason.TIME_EXPIRED,
                submittedAt = clientSubmittedAt,
                resourceLinkOpenedAt = null,
                resourceLinkCopiedAt = null
            )
        )

        assertThat(response.submittedAt).isEqualTo(examEndAt)
        assertThat(savedAttemptSlot.captured.submittedAt).isEqualTo(examEndAt)
        assertThat(savedAttemptSlot.captured.submissionReason).isEqualTo(ExamSubmissionReason.TIME_EXPIRED)
    }

    @Test
    fun `submitExam rejects client submittedAt in the far future`() {
        val level = DeaconsSchoolLevel(1L, "L1")
        val year = DeaconsSchoolYear(1L, "Y1")
        val student = createStudent(level, year)
        val now = Instant.now()
        val exam = Exam(10L, "Exam", null, level, null, setOf(year), BigDecimal("10.00"), false, now.minusSeconds(3600), now.plusSeconds(3600), now.minusSeconds(3700), student)
        val attempt = ExamAttempt(
            UUID.randomUUID(),
            exam,
            student,
            ExamAttemptStatus.IN_PROGRESS,
            startedAt = now.minusSeconds(600),
            rawBasePointsSum = BigDecimal("1.00"),
            maxPossibleScore = BigDecimal("10.00")
        )

        every { examRepository.findDetailedById(10L) } returns exam
        every { userRepository.findById(student.id) } returns Optional.of(student)
        every { attemptRepository.findActiveByExamIdAndUserIdForUpdate(10L, student.id) } returns attempt

        assertThrows<ExamValidationException> {
            studentExamService.submitExam(
                student.id,
                10L,
                SubmitExamRequest(
                    answers = emptyList(),
                    submissionReason = ExamSubmissionReason.REPEATED_APP_KILL,
                    submittedAt = now.plusSeconds(300),
                    resourceLinkOpenedAt = null,
                    resourceLinkCopiedAt = null
                )
            )
        }
    }
}
