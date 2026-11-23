package org.teEcclesia.exams

import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.PageRequest
import org.teEcclesia.exams.api.dto.request.SubmitAnswerRequest
import org.teEcclesia.exams.api.dto.request.SubmitExamRequest
import org.teEcclesia.exams.entity.Exam
import org.teEcclesia.exams.entity.ExamAnswer
import org.teEcclesia.exams.entity.ExamQuestion
import org.teEcclesia.exams.entity.ExamSubmission
import org.teEcclesia.exams.entity.enums.StudentExamStatus
import org.teEcclesia.exams.exception.ExamAlreadySubmittedException
import org.teEcclesia.exams.exception.ExamValidationException
import org.teEcclesia.exams.repository.ExamAnswerRepository
import org.teEcclesia.exams.repository.ExamQuestionRepository
import org.teEcclesia.exams.repository.ExamRepository
import org.teEcclesia.exams.repository.ExamSubmissionRepository
import org.teEcclesia.exams.repository.projection.ExamQuestionCountProjection
import org.teEcclesia.exams.service.StudentExamService
import org.teEcclesia.identity.entity.DeaconsSchoolRecord
import org.teEcclesia.identity.entity.User
import org.teEcclesia.identity.entity.enums.DeaconsSchoolStatus
import org.teEcclesia.identity.entity.enums.Gender
import org.teEcclesia.identity.entity.enums.UserRole
import org.teEcclesia.identity.entity.enums.UserStatus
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
    private val examQuestionRepository: ExamQuestionRepository = mockk()
    private val examSubmissionRepository: ExamSubmissionRepository = mockk()
    private val examAnswerRepository: ExamAnswerRepository = mockk()
    private val userRepository: UserRepository = mockk()

    private lateinit var studentExamService: StudentExamService

    @BeforeEach
    fun setUp() {
        studentExamService = StudentExamService(
            examRepository = examRepository,
            examQuestionRepository = examQuestionRepository,
            examSubmissionRepository = examSubmissionRepository,
            examAnswerRepository = examAnswerRepository,
            userRepository = userRepository
        )
    }

    private fun createStudentUser(
        id: UUID,
        level: DeaconsSchoolLevel?,
        year: DeaconsSchoolYear?,
        enrolled: Boolean
    ): User {
        val user = User(
            id = id,
            firstName = "John",
            secondName = "Mark",
            thirdName = "Paul",
            lastName = "Luke",
            displayName = "John Mark",
            nationalId = "12345678901234",
            phone = "01000000000",
            passwordHash = "hash",
            birthDate = LocalDate.of(2000, 1, 1),
            buildingNo = "1",
            street = "Main",
            area = "Area",
            floor = "1",
            specialMark = "Near church",
            gender = Gender.MALE,
            status = UserStatus.APPROVED,
            role = UserRole.MAKHDOOM,
            deaconsSchoolLevel = level,
            deaconsSchoolYear = year
        )
        if (enrolled) {
            user.deaconsSchoolRecords.add(
                DeaconsSchoolRecord(
                    id = 1L,
                    user = user,
                    academicYear = 2026,
                    enrolled = true,
                    paid = true,
                    paidAmount = BigDecimal.TEN,
                    status = DeaconsSchoolStatus.COMPLETED
                )
            )
        }
        return user
    }

    @Test
    fun `getMyExams should return empty page if user is not enrolled`() {
        val userId = UUID.randomUUID()
        val user = createStudentUser(userId, null, null, enrolled = false)
        every { userRepository.findById(userId) } returns Optional.of(user)

        val pageable = PageRequest.of(0, 10)
        val result = studentExamService.getMyExams(userId, pageable)

        assertThat(result.content).isEmpty()
    }

    @Test
    fun `getMyExams should return exams with status calculated`() {
        val userId = UUID.randomUUID()
        val level = DeaconsSchoolLevel(id = 1L, name = "Level 1")
        val year = DeaconsSchoolYear(id = 2L, name = "Year 2")
        val user = createStudentUser(userId, level, year, enrolled = true)
        every { userRepository.findById(userId) } returns Optional.of(user)

        val now = Instant.now()
        val adminUser = mockk<User>()
        val exam = Exam(
            id = 50L,
            title = "Hymns Exam",
            level = level,
            targetYears = setOf(year),
            startAt = now.minusSeconds(3600),
            endAt = now.plusSeconds(3600),
            createdBy = adminUser
        )

        val countProjection = mockk<ExamQuestionCountProjection>()
        every { countProjection.getExamId() } returns 50L
        every { countProjection.getQuestionCount() } returns 2L

        val pageable = PageRequest.of(0, 10)
        every { examRepository.findExamsForStudent(1L, 2L, pageable) } returns PageImpl(listOf(exam), pageable, 1L)
        every { examSubmissionRepository.findSubmittedExamIdsByUser(userId, listOf(50L)) } returns emptySet()
        every { examQuestionRepository.countQuestionsByExamIds(listOf(50L)) } returns listOf(countProjection)

        val result = studentExamService.getMyExams(userId, pageable)

        assertThat(result.content).hasSize(1)
        assertThat(result.content[0].id).isEqualTo(50L)
        assertThat(result.content[0].status).isEqualTo(StudentExamStatus.ACTIVE)
        assertThat(result.content[0].questionCount).isEqualTo(2)
    }

    @Test
    fun `submitExam should save submission and answers when all questions are answered`() {
        val userId = UUID.randomUUID()
        val level = DeaconsSchoolLevel(id = 1L, name = "Level 1")
        val year = DeaconsSchoolYear(id = 2L, name = "Year 2")
        val user = createStudentUser(userId, level, year, enrolled = true)
        every { userRepository.findById(userId) } returns Optional.of(user)

        val now = Instant.now()
        val adminUser = mockk<User>()
        val exam = Exam(
            id = 50L,
            title = "Rituals Exam",
            level = level,
            targetYears = setOf(year),
            startAt = now.minusSeconds(1800),
            endAt = now.plusSeconds(1800),
            createdBy = adminUser
        )
        val questionMock = ExamQuestion(id = 101L, exam = exam, questionText = "Q1?", questionOrder = 1)

        every { examRepository.findDetailedById(50L) } returns exam
        every { examQuestionRepository.findByExamIdOrderByQuestionOrderAsc(50L) } returns listOf(questionMock)
        every { examSubmissionRepository.existsByExamIdAndUserId(50L, userId) } returns false
        every { userRepository.getReferenceById(userId) } returns user
        every { examRepository.getReferenceById(50L) } returns exam

        val submissionMock = ExamSubmission(
            id = UUID.randomUUID(),
            exam = exam,
            user = user,
            submittedAt = now
        )
        every { examSubmissionRepository.save(any()) } returns submissionMock
        every { examQuestionRepository.getReferenceById(101L) } returns questionMock
        every { examAnswerRepository.saveAll(any<List<ExamAnswer>>()) } returns listOf(
            ExamAnswer(id = 1L, submission = submissionMock, question = questionMock, answerText = "Answer 1")
        )

        val request = SubmitExamRequest(
            answers = listOf(
                SubmitAnswerRequest(questionId = 101L, answerText = "Answer 1")
            )
        )

        val response = studentExamService.submitExam(userId, 50L, request)

        assertThat(response.examId).isEqualTo(50L)
        assertThat(response.submissionId).isEqualTo(submissionMock.id)

        verify { examSubmissionRepository.save(any()) }
        verify { examAnswerRepository.saveAll(any<List<ExamAnswer>>()) }
    }

    @Test
    fun `submitExam should throw ExamAlreadySubmittedException if user already submitted`() {
        val userId = UUID.randomUUID()
        val level = DeaconsSchoolLevel(id = 1L, name = "Level 1")
        val year = DeaconsSchoolYear(id = 2L, name = "Year 2")
        val user = createStudentUser(userId, level, year, enrolled = true)
        every { userRepository.findById(userId) } returns Optional.of(user)

        val now = Instant.now()
        val exam = Exam(
            id = 50L,
            title = "Rituals Exam",
            level = level,
            targetYears = setOf(year),
            startAt = now.minusSeconds(1800),
            endAt = now.plusSeconds(1800),
            createdBy = mockk()
        )

        every { examRepository.findDetailedById(50L) } returns exam
        every { examSubmissionRepository.existsByExamIdAndUserId(50L, userId) } returns true

        val request = SubmitExamRequest(answers = listOf())

        assertThrows<ExamAlreadySubmittedException> {
            studentExamService.submitExam(userId, 50L, request)
        }
    }

    @Test
    fun `submitExam should throw ExamValidationException when duplicate question ids are sent`() {
        val userId = UUID.randomUUID()
        val level = DeaconsSchoolLevel(id = 1L, name = "Level 1")
        val year = DeaconsSchoolYear(id = 2L, name = "Year 2")
        val user = createStudentUser(userId, level, year, enrolled = true)
        every { userRepository.findById(userId) } returns Optional.of(user)

        val now = Instant.now()
        val exam = Exam(
            id = 50L,
            title = "Rituals Exam",
            level = level,
            targetYears = setOf(year),
            startAt = now.minusSeconds(1800),
            endAt = now.plusSeconds(1800),
            createdBy = mockk()
        )
        val questionMock = ExamQuestion(id = 101L, exam = exam, questionText = "Q1?", questionOrder = 1)

        every { examRepository.findDetailedById(50L) } returns exam
        every { examSubmissionRepository.existsByExamIdAndUserId(50L, userId) } returns false
        every { examQuestionRepository.findByExamIdOrderByQuestionOrderAsc(50L) } returns listOf(questionMock)

        val request = SubmitExamRequest(
            answers = listOf(
                SubmitAnswerRequest(questionId = 101L, answerText = "Answer 1"),
                SubmitAnswerRequest(questionId = 101L, answerText = "Duplicate Answer")
            )
        )

        assertThrows<ExamValidationException> {
            studentExamService.submitExam(userId, 50L, request)
        }
    }
}
