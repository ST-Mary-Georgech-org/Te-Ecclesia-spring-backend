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
import org.teEcclesia.exams.api.dto.request.CreateExamRequest
import org.teEcclesia.exams.api.dto.request.CreateQuestionRequest
import org.teEcclesia.exams.entity.Exam
import org.teEcclesia.exams.entity.ExamQuestion
import org.teEcclesia.exams.entity.enums.AdminExamStatus
import org.teEcclesia.exams.exception.ExamValidationException
import org.teEcclesia.exams.repository.ExamQuestionRepository
import org.teEcclesia.exams.repository.ExamRepository
import org.teEcclesia.exams.repository.projection.AdminExamSummaryProjection
import org.teEcclesia.exams.repository.projection.DeaconsSchoolLevelExamCountProjection
import org.teEcclesia.exams.repository.projection.ExamQuestionCountProjection
import org.teEcclesia.exams.repository.projection.ExamTargetYearProjection
import org.teEcclesia.exams.service.AdminExamService
import org.teEcclesia.identity.entity.User
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolLevel
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolYear
import org.teEcclesia.identity.exception.ResourceNotFoundException
import org.teEcclesia.identity.repository.DeaconsSchoolLevelRepository
import org.teEcclesia.identity.repository.DeaconsSchoolYearRepository
import org.teEcclesia.identity.repository.UserRepository
import java.time.Instant
import java.util.UUID

class AdminExamServiceTest {

    private val examRepository: ExamRepository = mockk()
    private val examQuestionRepository: ExamQuestionRepository = mockk()
    private val levelRepository: DeaconsSchoolLevelRepository = mockk()
    private val yearRepository: DeaconsSchoolYearRepository = mockk()
    private val userRepository: UserRepository = mockk()

    private lateinit var adminExamService: AdminExamService

    @BeforeEach
    fun setUp() {
        adminExamService = AdminExamService(
            examRepository = examRepository,
            examQuestionRepository = examQuestionRepository,
            levelRepository = levelRepository,
            yearRepository = yearRepository,
            userRepository = userRepository
        )
    }

    @Test
    fun `getLevelsWithExamCount should return projected page mapped to response`() {
        val pageable = PageRequest.of(0, 10)
        val projection = mockk<DeaconsSchoolLevelExamCountProjection>()
        every { projection.getId() } returns 1L
        every { projection.getName() } returns "Level 1"
        every { projection.getExamCount() } returns 3L

        every { examRepository.findLevelsWithExamCount(pageable) } returns PageImpl(listOf(projection), pageable, 1L)

        val result = adminExamService.getLevelsWithExamCount(pageable)

        assertThat(result.content).hasSize(1)
        assertThat(result.content[0].id).isEqualTo(1L)
        assertThat(result.content[0].name).isEqualTo("Level 1")
        assertThat(result.content[0].examCount).isEqualTo(3L)
    }

    @Test
    fun `getExamsByLevel should return exams using batch count and target year projections`() {
        val pageable = PageRequest.of(0, 10)
        val now = Instant.now()
        val examProjection = mockk<AdminExamSummaryProjection>()
        every { examProjection.getId() } returns 10L
        every { examProjection.getTitle() } returns "Hymns Exam"
        every { examProjection.getDescription() } returns "Instructions"
        every { examProjection.getStartAt() } returns now.minusSeconds(3600)
        every { examProjection.getEndAt() } returns now.plusSeconds(3600)

        val countProjection = mockk<ExamQuestionCountProjection>()
        every { countProjection.getExamId() } returns 10L
        every { countProjection.getQuestionCount() } returns 4L

        val yearProjection = mockk<ExamTargetYearProjection>()
        every { yearProjection.getExamId() } returns 10L
        every { yearProjection.getYearId() } returns 2L

        every { examRepository.findSummariesByLevelId(1L, pageable) } returns PageImpl(listOf(examProjection), pageable, 1L)
        every { examQuestionRepository.countQuestionsByExamIds(listOf(10L)) } returns listOf(countProjection)
        every { examRepository.findTargetYearIdsByExamIds(listOf(10L)) } returns listOf(yearProjection)

        val result = adminExamService.getExamsByLevel(1L, pageable)

        assertThat(result.content).hasSize(1)
        assertThat(result.content[0].questionCount).isEqualTo(4)
        assertThat(result.content[0].targetYearIds).containsExactly(2L)
        assertThat(result.content[0].status).isEqualTo(AdminExamStatus.ACTIVE)
    }

    @Test
    fun `createExam should save exam and questions and return detail response`() {
        val creatorId = UUID.randomUUID()
        val userMock = mockk<User>()
        val levelMock = DeaconsSchoolLevel(id = 1L, name = "Level 1")
        val yearMock = DeaconsSchoolYear(id = 2L, name = "Year 2")

        every { levelRepository.existsById(1L) } returns true
        every { levelRepository.getReferenceById(1L) } returns levelMock
        every { userRepository.getReferenceById(creatorId) } returns userMock
        every { yearRepository.findAllById(listOf(2L)) } returns listOf(yearMock)

        val now = Instant.now()
        val startAt = now.minusSeconds(3600)
        val endAt = now.plusSeconds(3600)

        val request = CreateExamRequest(
            levelId = 1L,
            targetYearIds = listOf(2L),
            title = "Test Exam",
            description = "Exam Instructions",
            startAt = startAt,
            endAt = endAt,
            questions = listOf(
                CreateQuestionRequest(questionText = "Question 1?", questionOrder = 1)
            )
        )

        val savedExam = Exam(
            id = 10L,
            title = "Test Exam",
            description = "Exam Instructions",
            level = levelMock,
            targetYears = setOf(yearMock),
            startAt = startAt,
            endAt = endAt,
            createdBy = userMock
        )

        every { examRepository.save(any()) } returns savedExam

        val savedQuestion = ExamQuestion(
            id = 100L,
            exam = savedExam,
            questionText = "Question 1?",
            questionOrder = 1
        )
        every { examQuestionRepository.saveAll(any<List<ExamQuestion>>()) } returns listOf(savedQuestion)

        val result = adminExamService.createExam(creatorId, request)

        assertThat(result.id).isEqualTo(10L)
        assertThat(result.title).isEqualTo("Test Exam")
        assertThat(result.status).isEqualTo(AdminExamStatus.ACTIVE)
        assertThat(result.questions).hasSize(1)
        assertThat(result.questions[0].questionText).isEqualTo("Question 1?")

        verify { examRepository.save(any()) }
        verify { examQuestionRepository.saveAll(any<List<ExamQuestion>>()) }
    }

    @Test
    fun `createExam should throw ExamValidationException when end time is not after start time`() {
        val now = Instant.now()
        val request = CreateExamRequest(
            levelId = 1L,
            targetYearIds = listOf(2L),
            title = "Test Exam",
            description = null,
            startAt = now,
            endAt = now,
            questions = listOf(CreateQuestionRequest(questionText = "Question 1?", questionOrder = 1))
        )

        assertThrows<ExamValidationException> {
            adminExamService.createExam(UUID.randomUUID(), request)
        }
    }

    @Test
    fun `createExam should throw ResourceNotFoundException when level does not exist`() {
        val now = Instant.now()
        every { levelRepository.existsById(99L) } returns false
        val request = CreateExamRequest(
            levelId = 99L,
            targetYearIds = listOf(2L),
            title = "Test Exam",
            description = null,
            startAt = now,
            endAt = now.plusSeconds(3600),
            questions = listOf(CreateQuestionRequest(questionText = "Question 1?", questionOrder = 1))
        )

        assertThrows<ResourceNotFoundException> {
            adminExamService.createExam(UUID.randomUUID(), request)
        }
    }

    @Test
    fun `createExam should throw ResourceNotFoundException when any target year is missing`() {
        val now = Instant.now()
        every { levelRepository.existsById(1L) } returns true
        every { yearRepository.findAllById(listOf(2L, 3L)) } returns listOf(DeaconsSchoolYear(id = 2L, name = "Year 2"))

        val request = CreateExamRequest(
            levelId = 1L,
            targetYearIds = listOf(2L, 3L),
            title = "Test Exam",
            description = null,
            startAt = now,
            endAt = now.plusSeconds(3600),
            questions = listOf(CreateQuestionRequest(questionText = "Question 1?", questionOrder = 1))
        )

        assertThrows<ResourceNotFoundException> {
            adminExamService.createExam(UUID.randomUUID(), request)
        }
    }
}
