package org.teEcclesia.exams

import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.slot
import io.mockk.verify
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.teEcclesia.exams.api.dto.request.CreateQuestionTopicRequest
import org.teEcclesia.exams.api.dto.request.SaveBankQuestionAcceptedAnswerRequest
import org.teEcclesia.exams.api.dto.request.SaveBankQuestionOptionRequest
import org.teEcclesia.exams.api.dto.request.SaveBankQuestionRequest
import org.teEcclesia.exams.engine.TextNormalizer
import org.teEcclesia.exams.entity.QuestionBank
import org.teEcclesia.exams.entity.QuestionBankAcceptedAnswer
import org.teEcclesia.exams.entity.QuestionBankOption
import org.teEcclesia.exams.entity.QuestionTopic
import org.teEcclesia.exams.entity.QuestionTopicLesson
import org.teEcclesia.exams.entity.UserTestHelper
import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType
import org.teEcclesia.exams.exception.ExamValidationException
import org.teEcclesia.exams.exception.QuestionTopicAlreadyExistsException
import org.teEcclesia.exams.exception.QuestionTopicInUseException
import org.teEcclesia.exams.exception.QuestionTopicLessonInUseException
import org.teEcclesia.exams.repository.ExamAttemptQuestionRepository
import org.teEcclesia.exams.repository.ExamBlueprintRuleRepository
import org.teEcclesia.exams.repository.ExamPinnedQuestionRepository
import org.teEcclesia.exams.repository.ExamRepository
import org.teEcclesia.exams.repository.QuestionBankAcceptedAnswerRepository
import org.teEcclesia.exams.repository.QuestionBankOptionRepository
import org.teEcclesia.exams.repository.QuestionBankRepository
import org.teEcclesia.exams.repository.QuestionTopicLessonRepository
import org.teEcclesia.exams.repository.QuestionTopicRepository
import org.teEcclesia.exams.service.AdminQuestionBankService
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolLevel
import org.teEcclesia.identity.repository.DeaconsSchoolLevelRepository
import org.teEcclesia.identity.repository.UserRepository
import java.math.BigDecimal

class AdminQuestionBankServiceTest {

    private val levelRepository: DeaconsSchoolLevelRepository = mockk()
    private val userRepository: UserRepository = mockk()
    private val topicRepository: QuestionTopicRepository = mockk()
    private val topicLessonRepository: QuestionTopicLessonRepository = mockk()
    private val bankRepository: QuestionBankRepository = mockk()
    private val optionRepository: QuestionBankOptionRepository = mockk()
    private val acceptedAnswerRepository: QuestionBankAcceptedAnswerRepository = mockk()
    private val examRepository: ExamRepository = mockk()
    private val blueprintRuleRepository: ExamBlueprintRuleRepository = mockk()
    private val attemptQuestionRepository: ExamAttemptQuestionRepository = mockk()
    private val pinnedQuestionRepository: ExamPinnedQuestionRepository = mockk()
    private val textNormalizer = TextNormalizer()
    private val examMediaStorageService = ExamMediaTestHelper.mockStorageService("http://cdn.test")

    private lateinit var service: AdminQuestionBankService

    @BeforeEach
    fun setUp() {
        service = AdminQuestionBankService(
            levelRepository = levelRepository,
            userRepository = userRepository,
            questionTopicRepository = topicRepository,
            questionTopicLessonRepository = topicLessonRepository,
            questionBankRepository = bankRepository,
            questionBankOptionRepository = optionRepository,
            questionBankAcceptedAnswerRepository = acceptedAnswerRepository,
            examRepository = examRepository,
            examBlueprintRuleRepository = blueprintRuleRepository,
            examAttemptQuestionRepository = attemptQuestionRepository,
            examPinnedQuestionRepository = pinnedQuestionRepository,
            textNormalizer = textNormalizer,
            examMediaStorageService = examMediaStorageService
        )
    }

    @Test
    fun `createTopic rejects duplicate name in same level`() {
        every { levelRepository.existsById(1L) } returns true
        every { topicRepository.existsByLevelIdAndNameIgnoreCase(1L, "طقس") } returns true

        assertThrows<QuestionTopicAlreadyExistsException> {
            service.createTopic(1L, CreateQuestionTopicRequest("طقس"))
        }
    }

    @Test
    fun `createQuestion stores pre-normalized text for SHORT_ANSWER`() {
        val level = DeaconsSchoolLevel(1L, "Level 1")
        val admin = UserTestHelper.adminUser()
        every { levelRepository.existsById(1L) } returns true
        every { levelRepository.getReferenceById(1L) } returns level
        every { userRepository.getReferenceById(admin.id) } returns admin

        val savedSlot = slot<QuestionBank>()
        every { bankRepository.save(capture(savedSlot)) } answers {
            savedSlot.captured.copy(id = 55L)
        }
        val acceptedSlot = slot<List<QuestionBankAcceptedAnswer>>()
        every { acceptedAnswerRepository.saveAll(capture(acceptedSlot)) } answers { acceptedSlot.captured }

        val result = service.createQuestion(
            creatorId = admin.id,
            levelId = 1L,
            request = SaveBankQuestionRequest(
                topicId = null,
                lessonId = null,
                questionType = QuestionType.SHORT_ANSWER,
                difficulty = QuestionDifficulty.EASY,
                questionText = "ما هو أول شهر قبطي؟",
                basePoints = BigDecimal("2.00"),
                hint = null,
                imageUrl = "http://cdn.test/exams/media/hint.jpg",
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
                acceptedAnswers = listOf(SaveBankQuestionAcceptedAnswerRequest(0, "تُوت"))
            )
        )

        assertThat(result.imagePath).isEqualTo("exams/media/hint.jpg")
        assertThat(result.imageUrl).isEqualTo("http://cdn.test/exams/media/hint.jpg")
        assertThat(acceptedSlot.captured).hasSize(1)
        assertThat(acceptedSlot.captured[0].normalizedText).isEqualTo("توت")
    }

    @Test
    fun `updateQuestion soft-archives old question and creates version 2 when already used in attempt`() {
        val level = DeaconsSchoolLevel(1L, "Level 1")
        val admin = UserTestHelper.adminUser()
        val existing = QuestionBank(
            id = 10L,
            level = level,
            questionType = QuestionType.TRUE_FALSE,
            difficulty = QuestionDifficulty.MEDIUM,
            questionText = "Old",
            basePoints = BigDecimal.ONE,
            isAutoGraded = true,
            correctBoolean = true,
            version = 1,
            createdBy = admin
        )
        every { bankRepository.findWithTopicById(10L) } returns existing
        every { attemptQuestionRepository.existsByQuestionId(10L) } returns true
        every { levelRepository.getReferenceById(1L) } returns level
        every { userRepository.getReferenceById(admin.id) } returns admin

        val savedList = mutableListOf<QuestionBank>()
        every { bankRepository.save(any()) } answers {
            val arg = firstArg<QuestionBank>()
            val out = if (arg.id == 0L) arg.copy(id = 11L) else arg
            savedList.add(out)
            out
        }

        val detail = service.updateQuestion(
            editorId = admin.id,
            questionId = 10L,
            request = SaveBankQuestionRequest(
                topicId = null,
                lessonId = null,
                questionType = QuestionType.TRUE_FALSE,
                difficulty = QuestionDifficulty.HARD,
                questionText = "Updated",
                basePoints = BigDecimal("2.00"),
                hint = null,
                imageUrl = null,
                isAutoGraded = true,
                shuffleOptions = false,
                allowPartialCredit = false,
                correctBoolean = false,
                caseSensitive = false,
                normalizeArabic = true,
                normalizeCopticDiacritics = true,
                allowedFileTypes = null,
                maxAudioDurationSeconds = null,
                options = emptyList(),
                acceptedAnswers = emptyList()
            )
        )

        assertThat(savedList).hasSize(2)
        assertThat(savedList[0].id).isEqualTo(10L)
        assertThat(savedList[0].isActive).isFalse()
        assertThat(detail.id).isEqualTo(11L)
        assertThat(detail.version).isEqualTo(2)
        assertThat(savedList[1].rootQuestionId).isEqualTo(10L)
    }

    @Test
    fun `deleteTopic clears non-blueprint references when topic is not in use`() {
        val level = DeaconsSchoolLevel(1L, "Level 1")
        val topic = QuestionTopic(5L, level, "طقس")
        every { topicRepository.findByIdAndLevelId(5L, 1L) } returns topic
        every { blueprintRuleRepository.existsByTopicId(5L) } returns false
        every { bankRepository.clearTopicReference(5L) } just runs
        every { topicLessonRepository.deleteByTopicId(5L) } just runs
        every { examRepository.clearDefaultTopicReference(5L) } just runs
        every { topicRepository.delete(topic) } just runs

        service.deleteTopic(1L, 5L)

        verify(exactly = 1) { bankRepository.clearTopicReference(5L) }
        verify(exactly = 1) { topicLessonRepository.deleteByTopicId(5L) }
        verify(exactly = 1) { examRepository.clearDefaultTopicReference(5L) }
        verify(exactly = 1) { topicRepository.delete(topic) }
    }

    @Test
    fun `deleteTopic throws QuestionTopicInUseException when referenced by blueprint rule`() {
        val level = DeaconsSchoolLevel(1L, "Level 1")
        val topic = QuestionTopic(5L, level, "طقس")
        every { topicRepository.findByIdAndLevelId(5L, 1L) } returns topic
        every { blueprintRuleRepository.existsByTopicId(5L) } returns true

        assertThrows<QuestionTopicInUseException> {
            service.deleteTopic(1L, 5L)
        }
    }

    @Test
    fun `deleteTopicLesson throws QuestionTopicLessonInUseException when referenced by blueprint rule`() {
        val level = DeaconsSchoolLevel(1L, "Level 1")
        val topic = QuestionTopic(5L, level, "طقس")
        val lesson = QuestionTopicLesson(9L, topic, 1, "Lesson 1")
        every { topicRepository.findByIdAndLevelId(5L, 1L) } returns topic
        every { topicLessonRepository.findByIdAndTopicId(9L, 5L) } returns lesson
        every { blueprintRuleRepository.existsByLessonId(9L) } returns true

        assertThrows<QuestionTopicLessonInUseException> {
            service.deleteTopicLesson(1L, 5L, 9L)
        }
    }

    @Test
    fun `createQuestion rejects blank questionText and invalid allowedFileTypes`() {
        val admin = UserTestHelper.adminUser()
        every { levelRepository.existsById(1L) } returns true

        assertThrows<ExamValidationException> {
            service.createQuestion(
                creatorId = admin.id,
                levelId = 1L,
                request = SaveBankQuestionRequest(
                    topicId = null,
                    lessonId = null,
                    questionType = QuestionType.ESSAY,
                    difficulty = QuestionDifficulty.EASY,
                    questionText = "   ",
                    basePoints = BigDecimal.ONE,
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
                    maxAudioDurationSeconds = null,
                    options = emptyList(),
                    acceptedAnswers = emptyList()
                )
            )
        }

        assertThrows<ExamValidationException> {
            service.createQuestion(
                creatorId = admin.id,
                levelId = 1L,
                request = SaveBankQuestionRequest(
                    topicId = null,
                    lessonId = null,
                    questionType = QuestionType.FILE_UPLOAD,
                    difficulty = QuestionDifficulty.EASY,
                    questionText = "Upload file",
                    basePoints = BigDecimal.ONE,
                    hint = null,
                    imageUrl = null,
                    isAutoGraded = false,
                    shuffleOptions = false,
                    allowPartialCredit = false,
                    correctBoolean = null,
                    caseSensitive = false,
                    normalizeArabic = true,
                normalizeCopticDiacritics = true,
                    allowedFileTypes = "exe,bat",
                    maxAudioDurationSeconds = null,
                    options = emptyList(),
                    acceptedAnswers = emptyList()
                )
            )
        }
    }
}
