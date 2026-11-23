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
import org.teEcclesia.exams.entity.ExamQuestion
import org.teEcclesia.exams.entity.enums.AdminExamStatus
import org.teEcclesia.exams.repository.ExamQuestionRepository
import org.teEcclesia.exams.repository.ExamRepository
import org.teEcclesia.exams.service.AdminExamService
import org.teEcclesia.identity.entity.User
import org.teEcclesia.identity.entity.enums.Gender
import org.teEcclesia.identity.entity.enums.UserRole
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolLevel
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolYear
import org.teEcclesia.identity.repository.DeaconsSchoolLevelRepository
import org.teEcclesia.identity.repository.DeaconsSchoolYearRepository
import org.teEcclesia.identity.repository.UserRepository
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
    private lateinit var examQuestionRepository: ExamQuestionRepository

    @Autowired
    private lateinit var levelRepository: DeaconsSchoolLevelRepository

    @Autowired
    private lateinit var yearRepository: DeaconsSchoolYearRepository

    @Autowired
    private lateinit var userRepository: UserRepository

    @Autowired
    private lateinit var entityManagerFactory: EntityManagerFactory

    @Autowired
    private lateinit var transactionTemplate: TransactionTemplate

    private lateinit var seededLevel: DeaconsSchoolLevel
    private lateinit var seededExam: Exam
    private lateinit var seededYear1: DeaconsSchoolYear
    private lateinit var seededYear2: DeaconsSchoolYear

    @BeforeEach
    fun setUp() {
        val creator = userRepository.save(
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

        val now = Instant.now()
        seededExam = examRepository.save(
            Exam(
                title = "Hymns Exam",
                description = "Instructions",
                level = seededLevel,
                targetYears = setOf(seededYear1, seededYear2),
                startAt = now.minusSeconds(3600),
                endAt = now.plusSeconds(3600),
                createdBy = creator
            )
        )
        examQuestionRepository.save(
            ExamQuestion(
                exam = seededExam,
                questionText = "Question 1?",
                questionOrder = 1
            )
        )
    }

    @AfterEach
    fun tearDown() {
        examQuestionRepository.deleteAll()
        examRepository.deleteAll()
        yearRepository.deleteAll()
        levelRepository.deleteAll()
        userRepository.deleteAll()
    }

    @Test
    fun `getExamsByLevel should execute exactly 3 queries without loading user or profiles`() {
        val statistics = entityManagerFactory.unwrap(SessionFactory::class.java).statistics
        statistics.clear()

        val page = adminExamService.getExamsByLevel(seededLevel.id, PageRequest.of(0, 15))

        assertThat(statistics.prepareStatementCount).isEqualTo(3L)
        assertThat(page.content).hasSize(1)
        val summary = page.content[0]
        assertThat(summary.id).isEqualTo(seededExam.id)
        assertThat(summary.title).isEqualTo("Hymns Exam")
        assertThat(summary.levelId).isEqualTo(seededLevel.id)
        assertThat(summary.questionCount).isEqualTo(1)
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
}
