package org.teEcclesia.exams.integration

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.data.domain.PageRequest
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.TestPropertySource
import org.springframework.transaction.support.TransactionTemplate
import jakarta.persistence.EntityManager
import org.junit.jupiter.api.assertThrows
import org.teEcclesia.exams.ExamsTestApplication
import org.teEcclesia.exams.api.dto.request.CreateBlueprintRuleRequest
import org.teEcclesia.exams.api.dto.request.CreateExamRequest
import org.teEcclesia.exams.api.dto.request.CreatePinnedQuestionRequest
import org.teEcclesia.exams.api.dto.request.CreateQuestionTopicRequest
import org.teEcclesia.exams.api.dto.request.GradeAnswerRequest
import org.teEcclesia.exams.api.dto.request.GradeSubmissionRequest
import org.teEcclesia.exams.api.dto.request.SaveBankQuestionAcceptedAnswerRequest
import org.teEcclesia.exams.api.dto.request.SaveBankQuestionOptionRequest
import org.teEcclesia.exams.api.dto.request.SaveBankQuestionRequest
import org.teEcclesia.exams.api.dto.request.SubmitAnswerRequest
import org.teEcclesia.exams.api.dto.request.SubmitBlankAnswerRequest
import org.teEcclesia.exams.api.dto.request.SubmitExamRequest
import org.teEcclesia.exams.api.dto.request.SubmitMatchedPairRequest
import org.teEcclesia.exams.api.dto.request.UpdateAttemptMaxScoreRequest
import org.teEcclesia.exams.entity.enums.AdminSubmissionFilterStatus
import org.teEcclesia.exams.entity.enums.ExamSubmissionReason
import org.teEcclesia.exams.entity.enums.GradingActionType
import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType
import org.teEcclesia.exams.entity.enums.SubmissionGradingStatus
import org.teEcclesia.exams.exception.ExamValidationException
import org.teEcclesia.exams.repository.ExamAnswerRepository
import org.teEcclesia.exams.repository.ExamAnswerSelectionRepository
import org.teEcclesia.exams.repository.ExamAttemptQuestionRepository
import org.teEcclesia.exams.repository.ExamAttemptRepository
import org.teEcclesia.exams.repository.ExamBlueprintRuleRepository
import org.teEcclesia.exams.repository.ExamGradingLogItemRepository
import org.teEcclesia.exams.repository.ExamGradingLogRepository
import org.teEcclesia.exams.repository.ExamPinnedQuestionRepository
import org.teEcclesia.exams.repository.ExamRepository
import org.teEcclesia.exams.repository.QuestionBankAcceptedAnswerRepository
import org.teEcclesia.exams.repository.QuestionBankOptionRepository
import org.teEcclesia.exams.repository.QuestionBankRepository
import org.teEcclesia.exams.repository.QuestionTopicRepository
import org.teEcclesia.exams.service.AdminExamService
import org.teEcclesia.exams.service.AdminQuestionBankService
import org.teEcclesia.exams.service.StudentExamService
import org.teEcclesia.identity.entity.DeaconsSchoolRecord
import org.teEcclesia.identity.entity.User
import org.teEcclesia.identity.entity.enums.DeaconsSchoolStatus
import org.teEcclesia.identity.entity.enums.Gender
import org.teEcclesia.identity.entity.enums.UserRole
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolLevel
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolYear
import org.teEcclesia.identity.repository.DeaconsSchoolLevelRepository
import org.teEcclesia.identity.repository.DeaconsSchoolRecordRepository
import org.teEcclesia.identity.repository.DeaconsSchoolYearRepository
import org.teEcclesia.identity.repository.UserRepository
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

@SpringBootTest(classes = [ExamsTestApplication::class])
@ActiveProfiles("test")
@TestPropertySource(
    properties = [
        "spring.datasource.url=jdbc:h2:mem:exams_e2e_test;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect"
    ]
)
class ExamsEndToEndIntegrationTest {

    @Autowired private lateinit var bankService: AdminQuestionBankService
    @Autowired private lateinit var adminExamService: AdminExamService
    @Autowired private lateinit var studentExamService: StudentExamService
    @Autowired private lateinit var levelRepository: DeaconsSchoolLevelRepository
    @Autowired private lateinit var yearRepository: DeaconsSchoolYearRepository
    @Autowired private lateinit var userRepository: UserRepository
    @Autowired private lateinit var deaconsSchoolRecordRepository: DeaconsSchoolRecordRepository
    @Autowired private lateinit var answerSelectionRepository: ExamAnswerSelectionRepository
    @Autowired private lateinit var answerRepository: ExamAnswerRepository
    @Autowired private lateinit var gradingLogItemRepository: ExamGradingLogItemRepository
    @Autowired private lateinit var gradingLogRepository: ExamGradingLogRepository
    @Autowired private lateinit var attemptQuestionRepository: ExamAttemptQuestionRepository
    @Autowired private lateinit var attemptRepository: ExamAttemptRepository
    @Autowired private lateinit var pinnedQuestionRepository: ExamPinnedQuestionRepository
    @Autowired private lateinit var blueprintRuleRepository: ExamBlueprintRuleRepository
    @Autowired private lateinit var examRepository: ExamRepository
    @Autowired private lateinit var acceptedAnswerRepository: QuestionBankAcceptedAnswerRepository
    @Autowired private lateinit var optionRepository: QuestionBankOptionRepository
    @Autowired private lateinit var bankRepository: QuestionBankRepository
    @Autowired private lateinit var topicRepository: QuestionTopicRepository
    @Autowired private lateinit var entityManager: EntityManager
    @Autowired private lateinit var transactionTemplate: TransactionTemplate

    private lateinit var admin: User
    private lateinit var adultStudent: User
    private lateinit var kidsStudent: User
    private lateinit var level: DeaconsSchoolLevel
    private lateinit var year: DeaconsSchoolYear

    @BeforeEach
    fun setUp() {
        level = levelRepository.save(DeaconsSchoolLevel(name = "Level Alpha"))
        year = yearRepository.save(DeaconsSchoolYear(name = "Year 1"))
        admin = userRepository.save(
            User(
                firstName = "Admin",
                secondName = "A",
                thirdName = "B",
                lastName = "C",
                displayName = "Admin One",
                nationalId = "11111111111111",
                phone = "+201000000010",
                passwordHash = "hash",
                birthDate = LocalDate.of(1990, 1, 1),
                buildingNo = "1",
                street = "S",
                area = "A",
                floor = "1",
                specialMark = "M",
                gender = Gender.MALE,
                role = UserRole.ADMIN
            )
        )
        adultStudent = saveStudent("22222222222222", "+201000000020", "Adult Student")
        kidsStudent = saveStudent("33333333333333", "+201000000030", "Kids Student")
    }

    private fun saveStudent(nationalId: String, phone: String, name: String): User {
        val user = userRepository.save(
            User(
                firstName = name,
                secondName = "S",
                thirdName = "T",
                lastName = "U",
                displayName = name,
                nationalId = nationalId,
                phone = phone,
                passwordHash = "hash",
                birthDate = LocalDate.of(2015, 1, 1),
                buildingNo = "2",
                street = "S",
                area = "A",
                floor = "2",
                specialMark = "M",
                gender = Gender.MALE,
                role = UserRole.MAKHDOOM,
                deaconsSchoolLevel = level,
                deaconsSchoolYear = year
            )
        )
        deaconsSchoolRecordRepository.save(
            DeaconsSchoolRecord(
                user = user,
                academicYear = 2026,
                enrolled = true,
                paid = true,
                paidAmount = BigDecimal("100.00"),
                status = DeaconsSchoolStatus.COMPLETED
            )
        )
        return user
    }

    @AfterEach
    fun tearDown() {
        gradingLogItemRepository.deleteAll()
        gradingLogRepository.deleteAll()
        answerSelectionRepository.deleteAll()
        answerRepository.deleteAll()
        attemptQuestionRepository.deleteAll()
        attemptRepository.deleteAll()
        pinnedQuestionRepository.deleteAll()
        blueprintRuleRepository.deleteAll()
        examRepository.deleteAll()
        acceptedAnswerRepository.deleteAll()
        optionRepository.deleteAll()
        bankRepository.deleteAll()
        topicRepository.deleteAll()
        deaconsSchoolRecordRepository.deleteAll()
        userRepository.deleteAll()
        transactionTemplate.execute {
            entityManager.createNativeQuery(
                "UPDATE identity.users SET deacons_school_year_id = NULL, deacons_school_level_id = NULL"
            ).executeUpdate()
        }
        yearRepository.deleteAll()
        levelRepository.deleteAll()
    }

    @Test
    fun `full e2e flow from bank creation, blueprint exam, kids vs adults scaling, auto-grading, and admin manual grading`() {
        val topic = bankService.createTopic(level.id, CreateQuestionTopicRequest("طقس"))

        val mcq = bankService.createQuestion(
            admin.id,
            level.id,
            SaveBankQuestionRequest(
                topicId = topic.id,
                lessonId = null,
                questionType = QuestionType.MULTIPLE_CHOICE_SINGLE,
                difficulty = QuestionDifficulty.EASY,
                questionText = "أول شهور السنة القبطية؟",
                basePoints = BigDecimal("5.00"),
                hint = "يبدأ بحرف التاء",
                imageUrl = null,
                isAutoGraded = true,
                shuffleOptions = true,
                allowPartialCredit = false,
                correctBoolean = null,
                caseSensitive = false,
                normalizeArabic = true,
                normalizeCopticDiacritics = true,
                allowedFileTypes = null,
                maxAudioDurationSeconds = null,
                options = listOf(
                    SaveBankQuestionOptionRequest("توت", null, null, 1, null, true),
                    SaveBankQuestionOptionRequest("بابة", null, null, 2, null, false)
                ),
                acceptedAnswers = emptyList()
            )
        )

        val matching = bankService.createQuestion(
            admin.id,
            level.id,
            SaveBankQuestionRequest(
                topicId = topic.id,
                lessonId = null,
                questionType = QuestionType.MATCHING,
                difficulty = QuestionDifficulty.MEDIUM,
                questionText = "صل كل عيد بموعده",
                basePoints = BigDecimal("5.00"),
                hint = null,
                imageUrl = null,
                isAutoGraded = true,
                shuffleOptions = false,
                allowPartialCredit = false,
                correctBoolean = null,
                caseSensitive = false,
                normalizeArabic = true,
                normalizeCopticDiacritics = true,
                allowedFileTypes = null,
                maxAudioDurationSeconds = null,
                options = listOf(
                    SaveBankQuestionOptionRequest("النيروز", null, "1 توت", 1, null, false),
                    SaveBankQuestionOptionRequest("الصليب", null, "17 توت", 2, null, false)
                ),
                acceptedAnswers = emptyList()
            )
        )

        val fill = bankService.createQuestion(
            admin.id,
            level.id,
            SaveBankQuestionRequest(
                topicId = topic.id,
                lessonId = null,
                questionType = QuestionType.FILL_IN_THE_BLANK,
                difficulty = QuestionDifficulty.MEDIUM,
                questionText = "ولد المسيح في {{1}}",
                basePoints = BigDecimal("5.00"),
                hint = null,
                imageUrl = null,
                isAutoGraded = true,
                shuffleOptions = false,
                allowPartialCredit = false,
                correctBoolean = null,
                caseSensitive = false,
                normalizeArabic = true,
                normalizeCopticDiacritics = true,
                allowedFileTypes = null,
                maxAudioDurationSeconds = null,
                options = emptyList(),
                acceptedAnswers = listOf(SaveBankQuestionAcceptedAnswerRequest(1, "بيت لحم"))
            )
        )

        val audio = bankService.createQuestion(
            admin.id,
            level.id,
            SaveBankQuestionRequest(
                topicId = topic.id,
                lessonId = null,
                questionType = QuestionType.AUDIO_RECORDING,
                difficulty = QuestionDifficulty.HARD,
                questionText = "رتّل لحن أينيا",
                basePoints = BigDecimal("5.00"),
                hint = null,
                imageUrl = null,
                isAutoGraded = false,
                shuffleOptions = false,
                allowPartialCredit = false,
                correctBoolean = null,
                caseSensitive = false,
                normalizeArabic = true,
                normalizeCopticDiacritics = true,
                allowedFileTypes = null,
                maxAudioDurationSeconds = 120,
                options = emptyList(),
                acceptedAnswers = emptyList()
            )
        )

        val inventory = bankService.getBankInventory(level.id)
        assertThat(inventory).hasSize(4)

        val now = Instant.now()
        val createdExam = adminExamService.createExam(
            admin.id,
            CreateExamRequest(
                levelId = level.id,
                defaultTopicId = topic.id,
                targetYearIds = listOf(year.id),
                title = "امتحان طقس شامل",
                description = "اختبار",
                totalScore = BigDecimal("40.00"),
                shuffleQuestions = false,
                startAt = now.minusSeconds(60),
                endAt = now.plusSeconds(3600),
                blueprintRules = listOf(
                    CreateBlueprintRuleRequest(topic.id, emptyList(), QuestionType.MULTIPLE_CHOICE_SINGLE, QuestionDifficulty.EASY, 1, 1),
                    CreateBlueprintRuleRequest(topic.id, emptyList(), QuestionType.MATCHING, QuestionDifficulty.MEDIUM, 1, 2),
                    CreateBlueprintRuleRequest(topic.id, emptyList(), QuestionType.FILL_IN_THE_BLANK, QuestionDifficulty.MEDIUM, 1, 3)
                ),
                pinnedQuestions = listOf(CreatePinnedQuestionRequest(audio.id, 4)),
                blockedUserIds = emptyList(),
                minAttendancePercentage = null,
                attendanceEventIds = emptyList(),
                showQuestionPoints = true,
                durationMinutes = null,
                resourceUrl = null,
                resourceLabel = null
            )
        )
        assertThat(createdExam.showQuestionPoints).isTrue()

        val kidsDetails = studentExamService.getExamDetailsForSolving(kidsStudent.id, createdExam.id, "KIDS")
        assertThat(kidsDetails.showQuestionPoints).isTrue()
        assertThat(kidsDetails.questions).hasSize(3)
        assertThat(kidsDetails.questions.none { it.questionType == QuestionType.AUDIO_RECORDING }).isTrue()
        val kidsScaleSum = kidsDetails.questions.fold(BigDecimal.ZERO) { acc, q -> acc.add(requireNotNull(q.scaledPoints)) }
        assertThat(kidsScaleSum).isEquivalentAccordingToCompareTo(BigDecimal("40.00"))

        val adultDetailsFirst = studentExamService.getExamDetailsForSolving(adultStudent.id, createdExam.id, "ADULTS")
        val adultDetailsReload = studentExamService.getExamDetailsForSolving(adultStudent.id, createdExam.id, "ADULTS")
        assertThat(adultDetailsFirst.attemptId).isEqualTo(adultDetailsReload.attemptId)
        assertThat(adultDetailsFirst.questions).hasSize(4)
        adultDetailsFirst.questions.forEach { assertThat(requireNotNull(it.scaledPoints)).isEquivalentAccordingToCompareTo(BigDecimal("10.00")) }

        val mcqOptionId = mcq.options.first { it.isCorrect }.id
        val matchingDetails = adultDetailsFirst.questions.first { it.id == matching.id }
        val matchingBankOptions = optionRepository.findByQuestionIdOrderByDisplayOrderAsc(matching.id)
        val pairs = matchingBankOptions.map { opt ->
            SubmitMatchedPairRequest(opt.id, opt.matchKey!!)
        }
        assertThat(matchingDetails.matchingRightItems.map { it.matchKey }).containsExactlyElementsIn(pairs.map { it.rightMatchKey })

        val submissionRes = studentExamService.submitExam(
            adultStudent.id,
            createdExam.id,
            SubmitExamRequest(
                answers = listOf(
                    SubmitAnswerRequest(mcq.id, null, null, listOf(mcqOptionId), null, null, null, null, null, null, null, null),
                    SubmitAnswerRequest(matching.id, null, null, null, pairs, null, null, null, null, null, null, null),
                    SubmitAnswerRequest(fill.id, null, null, null, null, null, listOf(SubmitBlankAnswerRequest(1, "بيت لحم")), null, null, null, null, null),
                    SubmitAnswerRequest(
                        audio.id,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        "exams/${createdExam.id}/submissions/${adultStudent.id}/q-${audio.id}-1.m4a",
                        "rec.m4a",
                        "audio/mp4",
                        1024L,
                        45
                    )
                ),
                submissionReason = ExamSubmissionReason.NORMAL,
                submittedAt = null,
                resourceLinkOpenedAt = null,
                resourceLinkCopiedAt = null
            )
        )

        val submissionsPage = adminExamService.getExamSubmissions(
            createdExam.id,
            AdminSubmissionFilterStatus.PENDING_MANUAL_REVIEW,
            PageRequest.of(0, 10)
        )
        assertThat(submissionsPage.pendingReviewCount).isEqualTo(1L)
        assertThat(submissionsPage.submissions.content[0].autoGradedScore).isEquivalentAccordingToCompareTo(BigDecimal("30.00"))
        assertThat(submissionsPage.submissions.content[0].pendingManualQuestionsCount).isEqualTo(1)
        assertThat(submissionsPage.submissions.content[0].submissionReason).isEqualTo(ExamSubmissionReason.NORMAL)

        val detailBeforeGrade = adminExamService.getSubmissionDetail(createdExam.id, submissionRes.attemptId)
        val audioAnswer = detailBeforeGrade.answers.first { it.questionId == audio.id }
        assertThat(audioAnswer.fileUrl).contains("http://localhost:9000/cdn/exams/")

        val gradedDetail = adminExamService.gradeSubmission(
            admin.id,
            createdExam.id,
            submissionRes.attemptId,
            GradeSubmissionRequest(
                grades = listOf(GradeAnswerRequest(audioAnswer.answerId, BigDecimal("9.50"), "ممتاز"))
            )
        )
        assertThat(gradedDetail.gradingStatus).isEqualTo(SubmissionGradingStatus.FULLY_GRADED)
        assertThat(gradedDetail.autoGradedScore).isEquivalentAccordingToCompareTo(BigDecimal("30.00"))
        assertThat(gradedDetail.manualGradedScore).isEquivalentAccordingToCompareTo(BigDecimal("9.50"))
        assertThat(gradedDetail.totalScore).isEquivalentAccordingToCompareTo(BigDecimal("39.50"))

        val editedQuestion = bankService.updateQuestion(
            admin.id,
            mcq.id,
            SaveBankQuestionRequest(
                topicId = topic.id,
                lessonId = null,
                questionType = QuestionType.MULTIPLE_CHOICE_SINGLE,
                difficulty = QuestionDifficulty.EASY,
                questionText = "تم تعديل السؤال",
                basePoints = BigDecimal("5.00"),
                hint = null,
                imageUrl = null,
                isAutoGraded = true,
                shuffleOptions = true,
                allowPartialCredit = false,
                correctBoolean = null,
                caseSensitive = false,
                normalizeArabic = true,
                normalizeCopticDiacritics = true,
                allowedFileTypes = null,
                maxAudioDurationSeconds = null,
                options = listOf(
                    SaveBankQuestionOptionRequest("توت", null, null, 1, null, true),
                    SaveBankQuestionOptionRequest("هاتور", null, null, 2, null, false)
                ),
                acceptedAnswers = emptyList()
            )
        )
        assertThat(editedQuestion.version).isEqualTo(2)
        assertThat(bankRepository.findById(mcq.id).get().isActive).isFalse()

        val oldReviewStillPreserved = adminExamService.getSubmissionDetail(createdExam.id, submissionRes.attemptId)
        assertThat(oldReviewStillPreserved.answers.first { it.questionId == mcq.id }.questionText).isEqualTo("أول شهور السنة القبطية؟")

        val updatedExam = adminExamService.updateExam(
            createdExam.id,
            CreateExamRequest(
                levelId = level.id,
                defaultTopicId = topic.id,
                targetYearIds = listOf(year.id),
                title = "امتحان طقس شامل - محدث",
                description = "اختبار محدث",
                totalScore = BigDecimal("40.00"),
                shuffleQuestions = false,
                startAt = now.minusSeconds(60),
                endAt = now.plusSeconds(3600),
                blueprintRules = listOf(
                    CreateBlueprintRuleRequest(topic.id, emptyList(), QuestionType.MULTIPLE_CHOICE_SINGLE, QuestionDifficulty.EASY, 1, 1),
                    CreateBlueprintRuleRequest(topic.id, emptyList(), QuestionType.MATCHING, QuestionDifficulty.MEDIUM, 1, 2),
                    CreateBlueprintRuleRequest(topic.id, emptyList(), QuestionType.FILL_IN_THE_BLANK, QuestionDifficulty.MEDIUM, 1, 3)
                ),
                pinnedQuestions = listOf(CreatePinnedQuestionRequest(audio.id, 4)),
                blockedUserIds = emptyList(),
                minAttendancePercentage = null,
                attendanceEventIds = emptyList(),
                durationMinutes = null,
                resourceUrl = null,
                resourceLabel = null
            )
        )
        assertThat(updatedExam.title).isEqualTo("امتحان طقس شامل - محدث")
        assertThat(updatedExam.showQuestionPoints).isFalse()

        val regradedDetail = adminExamService.gradeSubmission(
            admin.id,
            createdExam.id,
            submissionRes.attemptId,
            GradeSubmissionRequest(
                grades = listOf(GradeAnswerRequest(audioAnswer.answerId, BigDecimal("10.00"), "تعديل الدرجة"))
            )
        )
        assertThat(regradedDetail.totalScore).isEquivalentAccordingToCompareTo(BigDecimal("40.00"))
        assertThat(regradedDetail.answers.first { it.answerId == audioAnswer.answerId }.isCorrect).isTrue()

        val rescaledDetail = adminExamService.updateAttemptMaxScore(
            admin.id,
            createdExam.id,
            submissionRes.attemptId,
            UpdateAttemptMaxScoreRequest(BigDecimal("20.00"))
        )
        assertThat(rescaledDetail.maxPossibleScore).isEquivalentAccordingToCompareTo(BigDecimal("20.00"))
        assertThat(rescaledDetail.totalScore).isEquivalentAccordingToCompareTo(BigDecimal("20.00"))
        rescaledDetail.answers.forEach { ans ->
            assertThat(ans.maxPoints).isEquivalentAccordingToCompareTo(BigDecimal("5.00"))
            assertThat(ans.earnedPoints).isEquivalentAccordingToCompareTo(BigDecimal("5.00"))
        }

        val archivedDetail = adminExamService.archiveSubmission(admin.id, createdExam.id, submissionRes.attemptId)
        assertThat(archivedDetail.isArchived).isTrue()
        assertThat(archivedDetail.archivedByName).isEqualTo("Admin One")

        val archivedPage = adminExamService.getExamSubmissions(
            createdExam.id,
            AdminSubmissionFilterStatus.ARCHIVED,
            PageRequest.of(0, 10)
        )
        assertThat(archivedPage.archivedCount).isEqualTo(1L)
        assertThat(archivedPage.totalSubmissions).isEqualTo(0L)
        assertThat(archivedPage.submissions.content).hasSize(1)

        val retakeDetails = studentExamService.getExamDetailsForSolving(adultStudent.id, createdExam.id, "ADULTS")
        assertThat(retakeDetails.attemptId).isNotEqualTo(submissionRes.attemptId)
        assertThat(retakeDetails.showQuestionPoints).isFalse()
        assertThat(retakeDetails.questions.all { it.scaledPoints == null }).isTrue()

        assertThrows<ExamValidationException> {
            adminExamService.unarchiveSubmission(admin.id, createdExam.id, submissionRes.attemptId)
        }

        val forcedRes = studentExamService.submitExam(
            adultStudent.id,
            createdExam.id,
            SubmitExamRequest(
                answers = emptyList(),
                submissionReason = ExamSubmissionReason.USER_BACK_EXIT,
                submittedAt = null,
                resourceLinkOpenedAt = null,
                resourceLinkCopiedAt = null
            )
        )
        val forcedDetail = adminExamService.getSubmissionDetail(createdExam.id, forcedRes.attemptId)
        assertThat(forcedDetail.gradingStatus).isEqualTo(SubmissionGradingStatus.PENDING_MANUAL_REVIEW)
        assertThat(forcedDetail.autoGradedScore).isEquivalentAccordingToCompareTo(BigDecimal.ZERO)
        assertThat(forcedDetail.totalScore).isNull()
        assertThat(forcedDetail.submissionReason).isEqualTo(ExamSubmissionReason.USER_BACK_EXIT)

        val allActivePage = adminExamService.getExamSubmissions(
            createdExam.id,
            AdminSubmissionFilterStatus.ALL,
            PageRequest.of(0, 10)
        )
        assertThat(allActivePage.submissions.content.first { it.attemptId == forcedRes.attemptId }.submissionReason)
            .isEqualTo(ExamSubmissionReason.USER_BACK_EXIT)

        val history = adminExamService.getSubmissionGradingHistory(
            createdExam.id,
            submissionRes.attemptId,
            PageRequest.of(0, 20)
        )
        assertThat(history.content.map { it.actionType }).containsExactly(
            GradingActionType.ARCHIVED,
            GradingActionType.MAX_SCORE_RESCALED,
            GradingActionType.MANUAL_GRADE,
            GradingActionType.MANUAL_GRADE,
            GradingActionType.AUTO_GRADED
        ).inOrder()
    }
}
