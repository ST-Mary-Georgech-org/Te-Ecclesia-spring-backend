package org.teEcclesia.exams.engine

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.teEcclesia.exams.entity.Exam
import org.teEcclesia.exams.entity.ExamBlueprintRule
import org.teEcclesia.exams.entity.ExamPinnedQuestion
import org.teEcclesia.exams.entity.QuestionBank
import org.teEcclesia.exams.entity.UserTestHelper
import org.teEcclesia.exams.entity.enums.AppFlavor
import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType
import org.teEcclesia.exams.exception.ExamNoEligibleQuestionsForKidsException
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolLevel
import java.math.BigDecimal
import java.time.Instant
import kotlin.random.Random

class ExamAttemptSamplerTest {

    private val sampler = ExamAttemptSampler()
    private val level = DeaconsSchoolLevel(id = 1L, name = "Level 1")
    private val creator = UserTestHelper.adminUser()

    private fun buildExam(totalScore: String, shuffleQuestions: Boolean = false): Exam {
        val now = Instant.now()
        return Exam(
            id = 1L,
            title = "Test",
            level = level,
            totalScore = BigDecimal(totalScore),
            shuffleQuestions = shuffleQuestions,
            startAt = now.minusSeconds(60),
            endAt = now.plusSeconds(3600),
            createdBy = creator
        )
    }

    private fun q(
        id: Long,
        basePoints: String = "6.00",
        type: QuestionType = QuestionType.MULTIPLE_CHOICE_SINGLE,
        difficulty: QuestionDifficulty = QuestionDifficulty.EASY,
        rootId: Long? = null
    ): QuestionBank {
        return QuestionBank(
            id = id,
            level = level,
            questionType = type,
            difficulty = difficulty,
            questionText = "Q$id",
            basePoints = BigDecimal(basePoints),
            rootQuestionId = rootId,
            createdBy = creator
        )
    }

    @Test
    fun `sampleQuestions scales 5 questions of 6 points each to exam total 40 making each 8`() {
        val exam = buildExam("40.00")
        val pool = (1L..5L).map { q(it, basePoints = "6.00") }
        val rule = ExamBlueprintRule(
            id = 1L,
            exam = exam,
            questionType = QuestionType.MULTIPLE_CHOICE_SINGLE,
            difficulty = QuestionDifficulty.EASY,
            questionCount = 5,
            displayOrder = 1
        )

        val sampled = sampler.sampleQuestions(exam, listOf(rule), emptyList(), pool, emptySet(), AppFlavor.ADULTS, Random(42))

        assertThat(sampled).hasSize(5)
        sampled.forEach { assertThat(it.scaledPoints).isEquivalentAccordingToCompareTo(BigDecimal("8.00")) }
        val total = sampled.fold(BigDecimal.ZERO) { acc, it -> acc.add(it.scaledPoints) }
        assertThat(total).isEquivalentAccordingToCompareTo(BigDecimal("40.00"))
    }

    @Test
    fun `sampleQuestions adjusts last question rounding remainder so total matches exactly`() {
        val exam = buildExam("10.00")
        val pool = (1L..3L).map { q(it, basePoints = "2.00") }
        val rule = ExamBlueprintRule(
            id = 1L,
            exam = exam,
            questionType = QuestionType.MULTIPLE_CHOICE_SINGLE,
            difficulty = QuestionDifficulty.EASY,
            questionCount = 3,
            displayOrder = 1
        )

        val sampled = sampler.sampleQuestions(exam, listOf(rule), emptyList(), pool, emptySet(), AppFlavor.ADULTS, Random(1))

        assertThat(sampled[0].scaledPoints).isEquivalentAccordingToCompareTo(BigDecimal("3.33"))
        assertThat(sampled[1].scaledPoints).isEquivalentAccordingToCompareTo(BigDecimal("3.33"))
        assertThat(sampled[2].scaledPoints).isEquivalentAccordingToCompareTo(BigDecimal("3.34"))
    }

    @Test
    fun `sampleQuestions excludes AUDIO_RECORDING for KIDS and rescales remaining questions to full totalScore`() {
        val exam = buildExam("40.00")
        val nonAudio = (1L..4L).map { q(it, basePoints = "6.00", type = QuestionType.MULTIPLE_CHOICE_SINGLE) }
        val audio = q(5L, basePoints = "6.00", type = QuestionType.AUDIO_RECORDING)
        val rules = listOf(
            ExamBlueprintRule(1L, exam, null, QuestionType.MULTIPLE_CHOICE_SINGLE, QuestionDifficulty.EASY, 4, 1),
            ExamBlueprintRule(2L, exam, null, QuestionType.AUDIO_RECORDING, QuestionDifficulty.EASY, 1, 2)
        )

        val sampled = sampler.sampleQuestions(
            exam,
            rules,
            emptyList(),
            nonAudio + audio,
            emptySet(),
            AppFlavor.KIDS,
            Random(7)
        )

        assertThat(sampled).hasSize(4)
        assertThat(sampled.none { it.question.questionType == QuestionType.AUDIO_RECORDING }).isTrue()
        sampled.forEach { assertThat(it.scaledPoints).isEquivalentAccordingToCompareTo(BigDecimal("10.00")) }
    }

    @Test
    fun `sampleQuestions throws ExamNoEligibleQuestionsForKidsException when exam has only audio questions`() {
        val exam = buildExam("10.00")
        val audio = q(1L, type = QuestionType.AUDIO_RECORDING)
        val pinned = ExamPinnedQuestion(1L, exam, audio, 1)

        assertThrows<ExamNoEligibleQuestionsForKidsException> {
            sampler.sampleQuestions(exam, emptyList(), listOf(pinned), listOf(audio), emptySet(), AppFlavor.KIDS)
        }
    }

    @Test
    fun `sampleQuestions prioritizes unseen questions before previously seen questions`() {
        val exam = buildExam("20.00")
        val q1Seen = q(1L)
        val q2Seen = q(2L)
        val q3VersionedSeen = q(3L, rootId = 99L)
        val q4Unseen = q(4L)
        val rule = ExamBlueprintRule(1L, exam, null, QuestionType.MULTIPLE_CHOICE_SINGLE, QuestionDifficulty.EASY, 2, 1)

        val sampled = sampler.sampleQuestions(
            exam = exam,
            rules = listOf(rule),
            pinnedQuestions = emptyList(),
            activePool = listOf(q1Seen, q2Seen, q3VersionedSeen, q4Unseen),
            seenRootIds = setOf(1L, 2L, 99L),
            appFlavor = AppFlavor.ADULTS,
            random = Random(10)
        )

        assertThat(sampled.map { it.question.id }).contains(4L)
    }

    @Test
    fun `sampleQuestions supports wildcard questionType and difficulty`() {
        val exam = buildExam("20.00")
        val q1 = q(1L, basePoints = "2.00", type = QuestionType.MULTIPLE_CHOICE_SINGLE, difficulty = QuestionDifficulty.EASY)
        val q2 = q(2L, basePoints = "2.00", type = QuestionType.TRUE_FALSE, difficulty = QuestionDifficulty.HARD)
        val rule = ExamBlueprintRule(
            id = 1L,
            exam = exam,
            topic = null,
            questionType = null,
            difficulty = null,
            questionCount = 2,
            displayOrder = 1
        )

        val sampled = sampler.sampleQuestions(
            exam = exam,
            rules = listOf(rule),
            pinnedQuestions = emptyList(),
            activePool = listOf(q1, q2),
            seenRootIds = emptySet(),
            appFlavor = AppFlavor.ADULTS,
            random = Random(3)
        )

        assertThat(sampled).hasSize(2)
        assertThat(sampled.map { it.question.id }).containsExactly(1L, 2L)
    }

    @Test
    fun `sampleQuestions with wildcard type excludes AUDIO_RECORDING for KIDS and rescales`() {
        val exam = buildExam("30.00")
        val q1 = q(1L, basePoints = "2.00", type = QuestionType.TRUE_FALSE)
        val q2 = q(2L, basePoints = "2.00", type = QuestionType.SHORT_ANSWER)
        val qAudio = q(3L, basePoints = "2.00", type = QuestionType.AUDIO_RECORDING)
        val rule = ExamBlueprintRule(
            id = 1L,
            exam = exam,
            topic = null,
            questionType = null,
            difficulty = null,
            questionCount = 3,
            displayOrder = 1
        )

        val sampled = sampler.sampleQuestions(
            exam = exam,
            rules = listOf(rule),
            pinnedQuestions = emptyList(),
            activePool = listOf(q1, q2, qAudio),
            seenRootIds = emptySet(),
            appFlavor = AppFlavor.KIDS,
            random = Random(5)
        )

        assertThat(sampled).hasSize(2)
        assertThat(sampled.none { it.question.questionType == QuestionType.AUDIO_RECORDING }).isTrue()
        sampled.forEach { assertThat(it.scaledPoints).isEquivalentAccordingToCompareTo(BigDecimal("15.00")) }
    }
}
