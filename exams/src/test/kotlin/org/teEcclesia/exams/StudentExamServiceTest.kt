package org.teEcclesia.exams

import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.teEcclesia.exams.api.dto.request.SubmitAnswerRequest
import org.teEcclesia.exams.api.dto.request.SubmitExamRequest
import org.teEcclesia.exams.engine.ExamAttemptSampler
import org.teEcclesia.exams.engine.ExamAutoGrader
import org.teEcclesia.exams.engine.TextNormalizer
import org.teEcclesia.exams.entity.Exam
import org.teEcclesia.exams.entity.ExamAnswer
import org.teEcclesia.exams.entity.ExamAttempt
import org.teEcclesia.exams.entity.ExamAttemptQuestion
import org.teEcclesia.exams.entity.QuestionBank
import org.teEcclesia.exams.entity.UserTestHelper
import org.teEcclesia.exams.entity.enums.ExamAttemptStatus
import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType
import org.teEcclesia.exams.exception.ExamAlreadySubmittedException
import org.teEcclesia.exams.exception.ExamValidationException
import org.teEcclesia.exams.repository.ExamAnswerRepository
import org.teEcclesia.exams.repository.ExamAnswerSelectionRepository
import org.teEcclesia.exams.repository.ExamAttemptQuestionRepository
import org.teEcclesia.exams.repository.ExamAttemptRepository
import org.teEcclesia.exams.repository.ExamBlueprintRuleRepository
import org.teEcclesia.exams.repository.ExamPinnedQuestionRepository
import org.teEcclesia.exams.repository.ExamRepository
import org.teEcclesia.exams.repository.QuestionBankAcceptedAnswerRepository
import org.teEcclesia.exams.repository.QuestionBankOptionRepository
import org.teEcclesia.exams.repository.QuestionBankRepository
import org.teEcclesia.exams.service.StudentExamService
import org.teEcclesia.identity.entity.DeaconsSchoolRecord
import org.teEcclesia.identity.entity.User
import org.teEcclesia.identity.entity.enums.DeaconsSchoolStatus
import org.teEcclesia.identity.entity.enums.Gender
import org.teEcclesia.identity.entity.enums.UserRole
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolLevel
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolYear
import org.teEcclesia.identity.repository.UserRepository
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.util.Optional
import java.util.UUID

class StudentExamServiceTest {

    private val examRepository: ExamRepository = mockk()
    private val blueprintRuleRepository: ExamBlueprintRuleRepository = mockk()
    private val pinnedQuestionRepository: ExamPinnedQuestionRepository = mockk()
    private val attemptRepository: ExamAttemptRepository = mockk()
    private val attemptQuestionRepository: ExamAttemptQuestionRepository = mockk()
    private val answerRepository: ExamAnswerRepository = mockk()
    private val answerSelectionRepository: ExamAnswerSelectionRepository = mockk()
    private val bankRepository: QuestionBankRepository = mockk()
    private val optionRepository: QuestionBankOptionRepository = mockk()
    private val acceptedAnswerRepository: QuestionBankAcceptedAnswerRepository = mockk()
    private val userRepository: UserRepository = mockk()
    private val textNormalizer = TextNormalizer()
    private val sampler = ExamAttemptSampler()
    private val autoGrader = ExamAutoGrader(textNormalizer)
    private val examMediaStorageService = ExamMediaTestHelper.mockStorageService("http://cdn.test")

    private lateinit var studentExamService: StudentExamService

    @BeforeEach
    fun setUp() {
        studentExamService = StudentExamService(
            examRepository = examRepository,
            examBlueprintRuleRepository = blueprintRuleRepository,
            examPinnedQuestionRepository = pinnedQuestionRepository,
            examAttemptRepository = attemptRepository,
            examAttemptQuestionRepository = attemptQuestionRepository,
            examAnswerRepository = answerRepository,
            examAnswerSelectionRepository = answerSelectionRepository,
            questionBankRepository = bankRepository,
            questionBankOptionRepository = optionRepository,
            questionBankAcceptedAnswerRepository = acceptedAnswerRepository,
            userRepository = userRepository,
            examAttemptSampler = sampler,
            examAutoGrader = autoGrader,
            textNormalizer = textNormalizer,
            examMediaStorageService = examMediaStorageService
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
        every { attemptRepository.findByExamIdAndUserId(10L, student.id) } returns attempt

        assertThrows<ExamAlreadySubmittedException> {
            studentExamService.getExamDetailsForSolving(student.id, 10L, "ADULTS")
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
        val q1 = QuestionBank(1L, level, null, QuestionType.ESSAY, QuestionDifficulty.EASY, "Q1", createdBy = student)
        val q2 = QuestionBank(2L, level, null, QuestionType.ESSAY, QuestionDifficulty.EASY, "Q2", createdBy = student)
        val aq1 = ExamAttemptQuestion(1L, attempt, q1, 1, BigDecimal.ONE, BigDecimal("10.00"), 1L, false)
        val aq2 = ExamAttemptQuestion(2L, attempt, q2, 2, BigDecimal.ONE, BigDecimal("10.00"), 2L, false)

        every { examRepository.findDetailedById(10L) } returns exam
        every { userRepository.findById(student.id) } returns Optional.of(student)
        every { attemptRepository.findByExamIdAndUserId(10L, student.id) } returns attempt
        every { attemptQuestionRepository.findByAttemptIdOrderByQuestionOrderAsc(attempt.id) } returns listOf(aq1, aq2)

        assertThrows<ExamValidationException> {
            studentExamService.submitExam(
                student.id,
                10L,
                SubmitExamRequest(
                    answers = listOf(
                        SubmitAnswerRequest(1L, "Ans", null, null, null, null, null, null, null, null, null, null),
                        SubmitAnswerRequest(1L, "Dup", null, null, null, null, null, null, null, null, null, null)
                    )
                )
            )
        }
    }
}
