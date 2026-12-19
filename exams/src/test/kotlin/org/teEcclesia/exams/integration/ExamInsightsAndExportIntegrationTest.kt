package org.teEcclesia.exams.integration

import com.google.common.truth.Truth.assertThat
import jakarta.persistence.EntityManager
import jakarta.persistence.EntityManagerFactory
import org.apache.poi.ss.usermodel.WorkbookFactory
import org.hibernate.SessionFactory
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.data.domain.PageRequest
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.TestPropertySource
import org.springframework.transaction.support.TransactionTemplate
import org.teEcclesia.exams.ExamsTestApplication
import org.teEcclesia.exams.entity.Exam
import org.teEcclesia.exams.entity.ExamAttempt
import org.teEcclesia.exams.entity.enums.AppFlavor
import org.teEcclesia.exams.entity.enums.AttemptEntrySource
import org.teEcclesia.exams.entity.enums.ExamAttemptStatus
import org.teEcclesia.exams.entity.enums.ExamSubmissionReason
import org.teEcclesia.exams.entity.enums.ExamType
import org.teEcclesia.exams.entity.enums.GradebookSortOption
import org.teEcclesia.exams.entity.enums.GradebookStudentStatus
import org.teEcclesia.exams.entity.enums.SubmissionGradingStatus
import org.teEcclesia.exams.repository.ExamAttemptRepository
import org.teEcclesia.exams.repository.ExamGradingLogRepository
import org.teEcclesia.exams.repository.ExamRepository
import org.teEcclesia.exams.service.ExamExcelExportService
import org.teEcclesia.exams.service.ExamInsightsService
import org.teEcclesia.identity.entity.DeaconsSchoolRecord
import org.teEcclesia.identity.entity.User
import org.teEcclesia.identity.entity.enums.DeaconsSchoolStatus
import org.teEcclesia.identity.entity.enums.Gender
import org.teEcclesia.identity.entity.enums.UserRole
import org.teEcclesia.identity.entity.enums.UserStatus
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolLevel
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolYear
import org.teEcclesia.identity.repository.DeaconsSchoolLevelRepository
import org.teEcclesia.identity.repository.DeaconsSchoolRecordRepository
import org.teEcclesia.identity.repository.DeaconsSchoolYearRepository
import org.teEcclesia.identity.repository.UserRepository
import java.io.ByteArrayInputStream
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

@SpringBootTest(classes = [ExamsTestApplication::class])
@ActiveProfiles("test")
@TestPropertySource(
    properties = [
        "spring.datasource.url=jdbc:h2:mem:insights_export_test;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect"
    ]
)
class ExamInsightsAndExportIntegrationTest {

    @Autowired private lateinit var examInsightsService: ExamInsightsService
    @Autowired private lateinit var examExcelExportService: ExamExcelExportService
    @Autowired private lateinit var examRepository: ExamRepository
    @Autowired private lateinit var attemptRepository: ExamAttemptRepository
    @Autowired private lateinit var gradingLogRepository: ExamGradingLogRepository
    @Autowired private lateinit var levelRepository: DeaconsSchoolLevelRepository
    @Autowired private lateinit var yearRepository: DeaconsSchoolYearRepository
    @Autowired private lateinit var userRepository: UserRepository
    @Autowired private lateinit var deaconsSchoolRecordRepository: DeaconsSchoolRecordRepository
    @Autowired private lateinit var entityManagerFactory: EntityManagerFactory
    @Autowired private lateinit var entityManager: EntityManager
    @Autowired private lateinit var transactionTemplate: TransactionTemplate

    private lateinit var adminUser: User
    private lateinit var level: DeaconsSchoolLevel
    private lateinit var year1: DeaconsSchoolYear
    private lateinit var exam1: Exam
    private lateinit var exam2: Exam

    @BeforeEach
    fun setUp() {
        cleanDatabase()
        level = levelRepository.save(DeaconsSchoolLevel(name = "Level Insights"))
        year1 = yearRepository.save(DeaconsSchoolYear(name = "Year 1"))
        adminUser = saveUser("Admin", "10000000000001", "+201000000201", UserRole.ADMIN, null, null, null)

        val s1 = saveUser("Alice", "10000000000002", "+201000000202", UserRole.MAKHDOOM, "S00000001", level, year1)
        val s2 = saveUser("Bob", "10000000000003", "+201000000203", UserRole.MAKHDOOM, "S00000002", level, year1)
        val s3 = saveUser("Charlie", "10000000000004", "+201000000204", UserRole.MAKHDOOM, "S00000003", level, year1)
        val s4 = saveUser("David", "10000000000005", "+201000000205", UserRole.MAKHDOOM, "S00000004", level, year1)
        val s5 = saveUser("Eve", "10000000000006", "+201000000206", UserRole.MAKHDOOM, "S00000005", level, year1)

        deaconsSchoolRecordRepository.saveAll(
            listOf(s1, s2, s3, s4, s5).map {
                DeaconsSchoolRecord(user = it, academicYear = 2026, enrolled = true, paid = true, paidAmount = BigDecimal("100.00"), status = DeaconsSchoolStatus.COMPLETED)
            }
        )

        val now = Instant.now()
        exam1 = examRepository.save(
            Exam(
                title = "Midterm Exam",
                level = level,
                targetYears = setOf(year1),
                totalScore = BigDecimal("20.00"),
                passingScore = BigDecimal("10.00"),
                startAt = now.minusSeconds(3600),
                endAt = now.plusSeconds(3600),
                createdBy = adminUser,
                examType = ExamType.ONLINE
            )
        )
        exam2 = examRepository.save(
            Exam(
                title = "Oral Exam",
                level = level,
                targetYears = setOf(year1),
                totalScore = BigDecimal("10.00"),
                passingScore = BigDecimal("5.00"),
                startAt = now,
                endAt = now,
                createdBy = adminUser,
                examType = ExamType.DIRECT_GRADE
            )
        )

        attemptRepository.saveAll(
            listOf(
                ExamAttempt(
                    exam = exam1,
                    user = s1,
                    attemptStatus = ExamAttemptStatus.SUBMITTED,
                    appFlavor = AppFlavor.ADULTS,
                    submittedAt = now,
                    gradingStatus = SubmissionGradingStatus.AUTO_GRADED,
                    rawBasePointsSum = BigDecimal("20.00"),
                    maxPossibleScore = BigDecimal("20.00"),
                    autoGradedScore = BigDecimal("18.00"),
                    totalScore = BigDecimal("18.00"),
                    gradedBy = adminUser,
                    gradedAt = now,
                    submissionReason = ExamSubmissionReason.NORMAL,
                    entrySource = AttemptEntrySource.ONLINE_SUBMISSION
                ),
                ExamAttempt(
                    exam = exam1,
                    user = s2,
                    attemptStatus = ExamAttemptStatus.SUBMITTED,
                    appFlavor = AppFlavor.ADULTS,
                    submittedAt = now,
                    gradingStatus = SubmissionGradingStatus.FULLY_GRADED,
                    rawBasePointsSum = BigDecimal("20.00"),
                    maxPossibleScore = BigDecimal("20.00"),
                    manualGradedScore = BigDecimal("8.00"),
                    totalScore = BigDecimal("8.00"),
                    gradedBy = adminUser,
                    gradedAt = now,
                    submissionReason = ExamSubmissionReason.NORMAL,
                    entrySource = AttemptEntrySource.DIRECT_GRADE
                ),
                ExamAttempt(
                    exam = exam1,
                    user = s3,
                    attemptStatus = ExamAttemptStatus.SUBMITTED,
                    appFlavor = AppFlavor.ADULTS,
                    submittedAt = now,
                    gradingStatus = SubmissionGradingStatus.PENDING_MANUAL_REVIEW,
                    rawBasePointsSum = BigDecimal("20.00"),
                    maxPossibleScore = BigDecimal("20.00"),
                    autoGradedScore = BigDecimal("5.00"),
                    submissionReason = ExamSubmissionReason.NORMAL,
                    entrySource = AttemptEntrySource.ONLINE_SUBMISSION
                ),
                ExamAttempt(
                    exam = exam1,
                    user = s4,
                    attemptStatus = ExamAttemptStatus.SUBMITTED,
                    appFlavor = AppFlavor.ADULTS,
                    submittedAt = now,
                    gradingStatus = SubmissionGradingStatus.FULLY_GRADED,
                    rawBasePointsSum = BigDecimal("20.00"),
                    maxPossibleScore = BigDecimal("20.00"),
                    totalScore = null,
                    gradedBy = adminUser,
                    gradedAt = now,
                    submissionReason = ExamSubmissionReason.NORMAL,
                    entrySource = AttemptEntrySource.DIRECT_GRADE,
                    absentMarkedAt = now
                ),
                ExamAttempt(
                    exam = exam2,
                    user = s1,
                    attemptStatus = ExamAttemptStatus.SUBMITTED,
                    appFlavor = AppFlavor.ADULTS,
                    submittedAt = now,
                    gradingStatus = SubmissionGradingStatus.FULLY_GRADED,
                    rawBasePointsSum = BigDecimal("10.00"),
                    maxPossibleScore = BigDecimal("10.00"),
                    manualGradedScore = BigDecimal("9.00"),
                    totalScore = BigDecimal("9.00"),
                    gradedBy = adminUser,
                    gradedAt = now,
                    submissionReason = ExamSubmissionReason.NORMAL,
                    entrySource = AttemptEntrySource.DIRECT_GRADE
                )
            )
        )
    }

    @AfterEach
    fun tearDown() {
        cleanDatabase()
    }

    @Test
    fun `should compute exam insights, filter and sort gradebook with bounded queries`() {
        val sessionFactory = entityManagerFactory.unwrap(SessionFactory::class.java)
        sessionFactory.statistics.isStatisticsEnabled = true
        sessionFactory.statistics.clear()

        val insights = examInsightsService.getExamInsights(exam1.id)

        assertThat(sessionFactory.statistics.prepareStatementCount).isAtMost(5L)
        assertThat(insights.eligibleCount).isEqualTo(5)
        assertThat(insights.submittedOnlineCount).isEqualTo(2)
        assertThat(insights.directGradedCount).isEqualTo(1)
        assertThat(insights.gradedCount).isEqualTo(2)
        assertThat(insights.pendingReviewCount).isEqualTo(1)
        assertThat(insights.absentCount).isEqualTo(1)
        assertThat(insights.notSubmittedCount).isEqualTo(1)
        assertThat(insights.averageScore).isEquivalentAccordingToCompareTo(BigDecimal("13.00"))
        assertThat(insights.medianScore).isEquivalentAccordingToCompareTo(BigDecimal("13.00"))
        assertThat(insights.highestScore).isEquivalentAccordingToCompareTo(BigDecimal("18.00"))
        assertThat(insights.lowestScore).isEquivalentAccordingToCompareTo(BigDecimal("8.00"))
        assertThat(insights.passedCount).isEqualTo(1)
        assertThat(insights.failedCount).isEqualTo(1)
        assertThat(insights.passRatePercentage).isEquivalentAccordingToCompareTo(BigDecimal("50.00"))
        assertThat(insights.scoreDistribution).hasSize(5)

        val allRows = examInsightsService.getExamGradebook(
            examId = exam1.id,
            status = null,
            yearId = null,
            search = null,
            sort = GradebookSortOption.SCORE_DESC,
            pageable = PageRequest.of(0, 20)
        )
        assertThat(allRows.content).hasSize(5)
        assertThat(allRows.content[0].studentName).isEqualTo("Alice Test User Account")
        assertThat(allRows.content[0].passed).isTrue()
        assertThat(allRows.content[1].studentName).isEqualTo("Bob Test User Account")
        assertThat(allRows.content[1].passed).isFalse()

        val absentOnly = examInsightsService.getExamGradebook(
            examId = exam1.id,
            status = GradebookStudentStatus.ABSENT,
            yearId = null,
            search = null,
            sort = GradebookSortOption.NAME_ASC,
            pageable = PageRequest.of(0, 20)
        )
        assertThat(absentOnly.content).hasSize(1)
        assertThat(absentOnly.content[0].studentName).isEqualTo("David Test User Account")

        val searchBob = examInsightsService.getExamGradebook(
            examId = exam1.id,
            status = null,
            yearId = null,
            search = "S00000002",
            sort = GradebookSortOption.NAME_ASC,
            pageable = PageRequest.of(0, 20)
        )
        assertThat(searchBob.content).hasSize(1)
        assertThat(searchBob.content[0].studentName).isEqualTo("Bob Test User Account")
    }

    @Test
    fun `should export exam excel and level combined excel with two sheets each`() {
        val examBytes = examExcelExportService.exportExamExcel(exam1.id)
        WorkbookFactory.create(ByteArrayInputStream(examBytes)).use { wb ->
            assertThat(wb.numberOfSheets).isEqualTo(2)
            assertThat(wb.getSheetName(0)).isEqualTo("Insights")
            assertThat(wb.getSheetName(1)).isEqualTo("Gradebook")
            val gradebookSheet = wb.getSheetAt(1)
            assertThat(gradebookSheet.lastRowNum).isEqualTo(5)
        }

        val levelBytes = examExcelExportService.exportLevelExcel(level.id, year1.id)
        WorkbookFactory.create(ByteArrayInputStream(levelBytes)).use { wb ->
            assertThat(wb.numberOfSheets).isEqualTo(2)
            assertThat(wb.getSheetName(0)).isEqualTo("Level Summary")
            assertThat(wb.getSheetName(1)).isEqualTo("Combined Gradebook")
            val combinedSheet = wb.getSheetAt(1)
            assertThat(combinedSheet.lastRowNum).isEqualTo(5)
        }
    }

    private fun saveUser(
        name: String,
        nationalId: String,
        phone: String,
        role: UserRole,
        code: String?,
        level: DeaconsSchoolLevel?,
        year: DeaconsSchoolYear?
    ): User {
        return userRepository.save(
            User(
                id = UUID.randomUUID(),
                firstName = name,
                secondName = "Test",
                thirdName = "User",
                lastName = "Account",
                displayName = name,
                nationalId = nationalId,
                phone = phone,
                passwordHash = "hash",
                birthDate = LocalDate.of(2000, 1, 1),
                buildingNo = "1",
                street = "Main",
                area = "Area",
                floor = "1",
                specialMark = "Mark",
                gender = Gender.MALE,
                status = UserStatus.APPROVED,
                role = role,
                code = code,
                deaconsSchoolLevel = level,
                deaconsSchoolYear = year
            )
        )
    }

    private fun cleanDatabase() {
        gradingLogRepository.deleteAll()
        attemptRepository.deleteAll()
        transactionTemplate.executeWithoutResult {
            entityManager.createNativeQuery("DELETE FROM exams.exam_target_years").executeUpdate()
            entityManager.createNativeQuery("DELETE FROM exams.exams").executeUpdate()
            entityManager.createNativeQuery("DELETE FROM identity.deacons_school_records").executeUpdate()
            entityManager.createNativeQuery("DELETE FROM identity.users").executeUpdate()
        }
        yearRepository.deleteAll()
        levelRepository.deleteAll()
    }
}
