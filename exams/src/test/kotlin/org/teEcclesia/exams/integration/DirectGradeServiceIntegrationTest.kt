package org.teEcclesia.exams.integration

import com.google.common.truth.Truth.assertThat
import jakarta.persistence.EntityManager
import org.apache.poi.ss.usermodel.WorkbookFactory
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.data.domain.PageRequest
import org.springframework.mock.web.MockMultipartFile
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.TestPropertySource
import org.springframework.transaction.support.TransactionTemplate
import org.teEcclesia.exams.ExamsTestApplication
import org.teEcclesia.exams.api.dto.request.CreateExamRequest
import org.teEcclesia.exams.api.dto.request.DirectGradeEntryRequest
import org.teEcclesia.exams.api.dto.request.SaveDirectGradesRequest
import org.teEcclesia.exams.entity.Exam
import org.teEcclesia.exams.entity.ExamAttempt
import org.teEcclesia.exams.entity.enums.AppFlavor
import org.teEcclesia.exams.entity.enums.AttemptEntrySource
import org.teEcclesia.exams.entity.enums.ExamAttemptStatus
import org.teEcclesia.exams.entity.enums.ExamSubmissionReason
import org.teEcclesia.exams.entity.enums.ExamType
import org.teEcclesia.exams.entity.enums.GradingActionType
import org.teEcclesia.exams.entity.enums.SubmissionGradingStatus
import org.teEcclesia.exams.exception.DirectGradeConflictException
import org.teEcclesia.exams.exception.ExamValidationException
import org.teEcclesia.exams.repository.ExamAttemptRepository
import org.teEcclesia.exams.repository.ExamGradingLogRepository
import org.teEcclesia.exams.repository.ExamRepository
import org.teEcclesia.exams.service.AdminExamService
import org.teEcclesia.exams.service.DirectGradeExcelImportService
import org.teEcclesia.exams.service.DirectGradeService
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
        "spring.datasource.url=jdbc:h2:mem:direct_grade_test;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect"
    ]
)
class DirectGradeServiceIntegrationTest {

    @Autowired private lateinit var adminExamService: AdminExamService
    @Autowired private lateinit var directGradeService: DirectGradeService
    @Autowired private lateinit var directGradeExcelImportService: DirectGradeExcelImportService
    @Autowired private lateinit var examRepository: ExamRepository
    @Autowired private lateinit var attemptRepository: ExamAttemptRepository
    @Autowired private lateinit var gradingLogRepository: ExamGradingLogRepository
    @Autowired private lateinit var levelRepository: DeaconsSchoolLevelRepository
    @Autowired private lateinit var yearRepository: DeaconsSchoolYearRepository
    @Autowired private lateinit var userRepository: UserRepository
    @Autowired private lateinit var deaconsSchoolRecordRepository: DeaconsSchoolRecordRepository
    @Autowired private lateinit var entityManager: EntityManager
    @Autowired private lateinit var transactionTemplate: TransactionTemplate

    private lateinit var adminUser: User
    private lateinit var level: DeaconsSchoolLevel
    private lateinit var year: DeaconsSchoolYear
    private lateinit var student1: User
    private lateinit var student2: User

    @BeforeEach
    fun setUp() {
        cleanDatabase()
        level = levelRepository.save(DeaconsSchoolLevel(name = "Level DG"))
        year = yearRepository.save(DeaconsSchoolYear(name = "Year DG 1"))
        adminUser = saveUser("Admin", "00000000000001", "+201000000101", UserRole.ADMIN, null, null, null)
        student1 = saveUser("Student One", "00000000000002", "+201000000102", UserRole.MAKHDOOM, "D10000001", level, year)
        student2 = saveUser("Student Two", "00000000000003", "+201000000103", UserRole.MAKHDOOM, "D10000002", level, year)
        deaconsSchoolRecordRepository.saveAll(
            listOf(
                DeaconsSchoolRecord(user = student1, academicYear = 2026, enrolled = true, paid = true, paidAmount = BigDecimal("100.00"), status = DeaconsSchoolStatus.COMPLETED),
                DeaconsSchoolRecord(user = student2, academicYear = 2026, enrolled = true, paid = true, paidAmount = BigDecimal("100.00"), status = DeaconsSchoolStatus.COMPLETED)
            )
        )
    }

    @AfterEach
    fun tearDown() {
        cleanDatabase()
    }

    @Test
    fun `should create direct grade exam, reject preview and type change, and save or delete direct grades`() {
        val now = Instant.now()
        val created = adminExamService.createExam(
            adminUser.id,
            CreateExamRequest(
                levelId = level.id,
                defaultTopicId = null,
                targetYearIds = listOf(year.id),
                title = "Oral Hymns Exam",
                description = "Paper and oral evaluation",
                totalScore = BigDecimal("20.00"),
                shuffleQuestions = false,
                startAt = now,
                endAt = now,
                blueprintRules = emptyList(),
                pinnedQuestions = emptyList(),
                blockedUserIds = emptyList(),
                minAttendancePercentage = null,
                attendanceEventIds = emptyList(),
                examType = ExamType.DIRECT_GRADE,
                passingScore = BigDecimal("12.00"),
                durationMinutes = null,
                resourceUrl = null,
                resourceLabel = null
            )
        )

        assertThat(created.examType).isEqualTo(ExamType.DIRECT_GRADE)
        assertThat(created.passingScore).isEquivalentAccordingToCompareTo(BigDecimal("12.00"))
        assertThat(created.resultsPublished).isFalse()

        assertThrows<ExamValidationException> {
            adminExamService.previewExamAsStudent(created.id, null)
        }

        assertThrows<ExamValidationException> {
            adminExamService.updateExam(
                created.id,
                CreateExamRequest(
                    levelId = level.id,
                    defaultTopicId = null,
                    targetYearIds = listOf(year.id),
                    title = "Oral Hymns Exam",
                    description = null,
                    totalScore = BigDecimal("20.00"),
                    shuffleQuestions = false,
                    startAt = now,
                    endAt = now.plusSeconds(3600),
                    blueprintRules = emptyList(),
                    pinnedQuestions = emptyList(),
                    blockedUserIds = emptyList(),
                    minAttendancePercentage = null,
                    attendanceEventIds = emptyList(),
                    examType = ExamType.ONLINE,
                    passingScore = BigDecimal("12.00"),
                    durationMinutes = null,
                    resourceUrl = null,
                    resourceLabel = null
                )
            )
        }

        val saveResult = directGradeService.saveDirectGrades(
            adminUser.id,
            created.id,
            SaveDirectGradesRequest(
                entries = listOf(
                    DirectGradeEntryRequest(
                        studentId = student1.id,
                        score = BigDecimal("17.50"),
                        absent = false,
                        notes = "Great pronunciation"
                    ),
                    DirectGradeEntryRequest(
                        studentId = student2.id,
                        score = null,
                        absent = true,
                        notes = "Excused"
                    )
                )
            )
        )

        assertThat(saveResult.savedCount).isEqualTo(2)
        assertThat(saveResult.gradedCount).isEqualTo(1)
        assertThat(saveResult.absentCount).isEqualTo(1)

        val attempt1 = attemptRepository.findByExamIdAndUserIdAndArchivedAtIsNull(created.id, student1.id)!!
        assertThat(attempt1.entrySource).isEqualTo(AttemptEntrySource.DIRECT_GRADE)
        assertThat(attempt1.totalScore).isEquivalentAccordingToCompareTo(BigDecimal("17.50"))
        assertThat(attempt1.graderNotes).isEqualTo("Great pronunciation")
        assertThat(attempt1.absentMarkedAt).isNull()

        val logs1 = gradingLogRepository.findProjectionsByAttemptIdOrderByCreatedAtDescIdDesc(attempt1.id, PageRequest.of(0, 10))
        assertThat(logs1.content).hasSize(1)
        assertThat(logs1.content[0].getActionType()).isEqualTo(GradingActionType.MANUAL_GRADE)

        val attempt2 = attemptRepository.findByExamIdAndUserIdAndArchivedAtIsNull(created.id, student2.id)!!
        assertThat(attempt2.absentMarkedAt).isNotNull()
        assertThat(attempt2.totalScore).isNull()

        directGradeService.deleteDirectGrade(adminUser.id, created.id, student2.id)
        assertThat(attemptRepository.findByExamIdAndUserIdAndArchivedAtIsNull(created.id, student2.id)).isNull()
    }

    @Test
    fun `should reject direct grade for student with active online submission`() {
        val now = Instant.now()
        val exam = examRepository.save(
            Exam(
                title = "Online Exam",
                level = level,
                targetYears = setOf(year),
                totalScore = BigDecimal("10.00"),
                startAt = now.minusSeconds(3600),
                endAt = now.plusSeconds(3600),
                createdBy = adminUser,
                examType = ExamType.ONLINE
            )
        )
        attemptRepository.save(
            ExamAttempt(
                exam = exam,
                user = student1,
                attemptStatus = ExamAttemptStatus.SUBMITTED,
                appFlavor = AppFlavor.ADULTS,
                submittedAt = now,
                gradingStatus = SubmissionGradingStatus.AUTO_GRADED,
                rawBasePointsSum = BigDecimal("10.00"),
                maxPossibleScore = BigDecimal("10.00"),
                autoGradedScore = BigDecimal("8.00"),
                totalScore = BigDecimal("8.00"),
                submissionReason = ExamSubmissionReason.NORMAL,
                entrySource = AttemptEntrySource.ONLINE_SUBMISSION
            )
        )

        assertThrows<DirectGradeConflictException> {
            directGradeService.saveDirectGrades(
                adminUser.id,
                exam.id,
                SaveDirectGradesRequest(
                    entries = listOf(
                        DirectGradeEntryRequest(
                            studentId = student1.id,
                            score = BigDecimal("9.00"),
                            absent = false,
                            notes = null
                        )
                    )
                )
            )
        }
    }

    @Test
    fun `should generate prefilled excel template and preview uploaded grades with validation`() {
        val now = Instant.now()
        val exam = examRepository.save(
            Exam(
                title = "Template Test Exam",
                level = level,
                targetYears = setOf(year),
                totalScore = BigDecimal("20.00"),
                startAt = now,
                endAt = now,
                createdBy = adminUser,
                examType = ExamType.DIRECT_GRADE
            )
        )

        directGradeService.saveDirectGrades(
            adminUser.id,
            exam.id,
            SaveDirectGradesRequest(
                entries = listOf(
                    DirectGradeEntryRequest(student1.id, BigDecimal("15.00"), false, "Initial")
                )
            )
        )

        val templateBytes = directGradeExcelImportService.generateImportTemplate(exam.id)
        WorkbookFactory.create(ByteArrayInputStream(templateBytes)).use { wb ->
            val gradesSheet = wb.getSheet("Grades")
            assertThat(gradesSheet).isNotNull()
            assertThat(gradesSheet.lastRowNum).isEqualTo(2)
            assertThat(gradesSheet.getRow(1).getCell(0).stringCellValue).isEqualTo("D10000001")
            assertThat(gradesSheet.getRow(1).getCell(3).numericCellValue).isEqualTo(15.0)
            assertThat(gradesSheet.getRow(2).getCell(0).stringCellValue).isEqualTo("D10000002")
        }

        val uploadBytes = XSSFWorkbook().use { wb ->
            val sheet = wb.createSheet("Grades")
            val header = sheet.createRow(0)
            listOf("student_code", "student_name", "deacons_year", "score", "absent", "notes").forEachIndexed { idx, col ->
                header.createCell(idx).setCellValue(col)
            }
            val r1 = sheet.createRow(1)
            r1.createCell(0).setCellValue("D10000001")
            r1.createCell(3).setCellValue(18.5)
            r1.createCell(4).setCellValue("FALSE")
            r1.createCell(5).setCellValue("Updated")

            val r2 = sheet.createRow(2)
            r2.createCell(0).setCellValue("D10000002")
            r2.createCell(4).setCellValue("نعم")

            val r3Untouched = sheet.createRow(3)
            r3Untouched.createCell(0).setCellValue("D99999999")

            val r4Invalid = sheet.createRow(4)
            r4Invalid.createCell(0).setCellValue("UNKNOWN1")
            r4Invalid.createCell(3).setCellValue(25.0)

            val out = java.io.ByteArrayOutputStream()
            wb.write(out)
            out.toByteArray()
        }

        val multipart = MockMultipartFile(
            "file",
            "grades.xlsx",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            uploadBytes
        )
        val preview = directGradeExcelImportService.previewImport(exam.id, multipart)

        assertThat(preview.skippedEmptyRowsCount).isEqualTo(1)
        assertThat(preview.totalRows).isEqualTo(3)
        assertThat(preview.validCount).isEqualTo(2)
        assertThat(preview.invalidCount).isEqualTo(1)
        assertThat(preview.items[0].warnings).isNotEmpty()
        assertThat(preview.items[0].existingScore).isEquivalentAccordingToCompareTo(BigDecimal("15.00"))
        assertThat(preview.items[1].absent).isTrue()
        assertThat(preview.items[2].valid).isFalse()
        assertThat(preview.items[2].errors).hasSize(2)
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
