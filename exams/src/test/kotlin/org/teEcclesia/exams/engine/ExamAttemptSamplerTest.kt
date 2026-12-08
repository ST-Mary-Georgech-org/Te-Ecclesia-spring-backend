package org.teEcclesia.exams.engine

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.teEcclesia.exams.entity.Exam
import org.teEcclesia.exams.entity.ExamBlueprintRule
import org.teEcclesia.exams.entity.ExamPinnedQuestion
import org.teEcclesia.exams.entity.QuestionBank
import org.teEcclesia.exams.entity.QuestionTopic
import org.teEcclesia.exams.entity.QuestionTopicLesson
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

    private fun candidate(
        id: Long,
        basePoints: String = "6.00",
        type: QuestionType = QuestionType.MULTIPLE_CHOICE_SINGLE,
        difficulty: QuestionDifficulty = QuestionDifficulty.EASY,
        rootId: Long? = null,
        topicId: Long? = null,
        lessonId: Long? = null
    ): QuestionPoolCandidate {
        return QuestionPoolCandidate(
            id = id,
            levelId = level.id,
            topicId = topicId,
            lessonId = lessonId,
            questionType = type,
            difficulty = difficulty,
            basePoints = BigDecimal(basePoints),
            rootQuestionId = rootId,
            isActive = true
        )
    }

    private fun pinnedBankQuestion(
        id: Long,
        basePoints: String = "6.00",
        type: QuestionType = QuestionType.MULTIPLE_CHOICE_SINGLE,
        difficulty: QuestionDifficulty = QuestionDifficulty.EASY
    ): QuestionBank {
        return QuestionBank(
            id = id,
            level = level,
            questionType = type,
            difficulty = difficulty,
            questionText = "Q$id",
            basePoints = BigDecimal(basePoints),
            createdBy = creator
        )
    }

    @Test
    fun `sampleQuestions scales 5 questions of 6 points each to exam total 40 making each 8`() {
        val exam = buildExam("40.00")
        val pool = (1L..5L).map { candidate(it, basePoints = "6.00") }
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
    fun `sampleQuestions distributes rounding remainder so total matches exactly`() {
        val exam = buildExam("10.00")
        val pool = (1L..3L).map { candidate(it, basePoints = "2.00") }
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
        val nonAudio = (1L..4L).map { candidate(it, basePoints = "6.00", type = QuestionType.MULTIPLE_CHOICE_SINGLE) }
        val audio = candidate(5L, basePoints = "6.00", type = QuestionType.AUDIO_RECORDING)
        val rules = listOf(
            ExamBlueprintRule(1L, exam, null, emptySet(), QuestionType.MULTIPLE_CHOICE_SINGLE, QuestionDifficulty.EASY, 4, 1),
            ExamBlueprintRule(2L, exam, null, emptySet(), QuestionType.AUDIO_RECORDING, QuestionDifficulty.EASY, 1, 2)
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
        assertThat(sampled.map { it.questionId }).doesNotContain(5L)
        sampled.forEach { assertThat(it.scaledPoints).isEquivalentAccordingToCompareTo(BigDecimal("10.00")) }
    }

    @Test
    fun `sampleQuestions throws ExamNoEligibleQuestionsForKidsException when exam has only audio questions`() {
        val exam = buildExam("10.00")
        val audioEntity = pinnedBankQuestion(1L, type = QuestionType.AUDIO_RECORDING)
        val audioCandidate = candidate(1L, type = QuestionType.AUDIO_RECORDING)
        val pinned = ExamPinnedQuestion(1L, exam, audioEntity, 1)

        assertThrows<ExamNoEligibleQuestionsForKidsException> {
            sampler.sampleQuestions(exam, emptyList(), listOf(pinned), listOf(audioCandidate), emptySet(), AppFlavor.KIDS)
        }
    }

    @Test
    fun `sampleQuestions prioritizes unseen questions before previously seen questions`() {
        val exam = buildExam("20.00")
        val q1Seen = candidate(1L)
        val q2Seen = candidate(2L)
        val q3VersionedSeen = candidate(3L, rootId = 99L)
        val q4Unseen = candidate(4L)
        val rule = ExamBlueprintRule(1L, exam, null, emptySet(), QuestionType.MULTIPLE_CHOICE_SINGLE, QuestionDifficulty.EASY, 2, 1)

        val sampled = sampler.sampleQuestions(
            exam = exam,
            rules = listOf(rule),
            pinnedQuestions = emptyList(),
            activePool = listOf(q1Seen, q2Seen, q3VersionedSeen, q4Unseen),
            seenRootIds = setOf(1L, 2L, 99L),
            appFlavor = AppFlavor.ADULTS,
            random = Random(10)
        )

        assertThat(sampled.map { it.questionId }).contains(4L)
    }

    @Test
    fun `sampleQuestions supports wildcard questionType and difficulty`() {
        val exam = buildExam("20.00")
        val q1 = candidate(1L, basePoints = "2.00", type = QuestionType.MULTIPLE_CHOICE_SINGLE, difficulty = QuestionDifficulty.EASY)
        val q2 = candidate(2L, basePoints = "2.00", type = QuestionType.TRUE_FALSE, difficulty = QuestionDifficulty.HARD)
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
        assertThat(sampled.map { it.questionId }).containsExactly(1L, 2L)
    }

    @Test
    fun `sampleQuestions with wildcard type excludes AUDIO_RECORDING for KIDS and rescales`() {
        val exam = buildExam("30.00")
        val q1 = candidate(1L, basePoints = "2.00", type = QuestionType.TRUE_FALSE)
        val q2 = candidate(2L, basePoints = "2.00", type = QuestionType.SHORT_ANSWER)
        val qAudio = candidate(3L, basePoints = "2.00", type = QuestionType.AUDIO_RECORDING)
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
        assertThat(sampled.map { it.questionId }).doesNotContain(3L)
        sampled.forEach { assertThat(it.scaledPoints).isEquivalentAccordingToCompareTo(BigDecimal("15.00")) }
    }

    @Test
    fun `sampleQuestions filters by multi-lesson rules and handles overlapping rules via max flow`() {
        val exam = buildExam("20.00")
        val topic = QuestionTopic(id = 10L, level = level, name = "طقس")
        val lesson1 = QuestionTopicLesson(id = 101L, topic = topic, lessonNumber = 1, title = "L1")
        val lesson2 = QuestionTopicLesson(id = 102L, topic = topic, lessonNumber = 2, title = "L2")
        val lesson3 = QuestionTopicLesson(id = 103L, topic = topic, lessonNumber = 3, title = "L3")

        val q1 = candidate(1L, basePoints = "2.00", topicId = topic.id, lessonId = lesson1.id)
        val q2 = candidate(2L, basePoints = "2.00", topicId = topic.id, lessonId = lesson2.id)
        val q3 = candidate(3L, basePoints = "2.00", topicId = topic.id, lessonId = lesson3.id)

        val broadRule = ExamBlueprintRule(
            id = 1L,
            exam = exam,
            topic = topic,
            lessons = emptySet(),
            questionType = null,
            difficulty = null,
            questionCount = 1,
            displayOrder = 1
        )
        val multiLessonRule = ExamBlueprintRule(
            id = 2L,
            exam = exam,
            topic = topic,
            lessons = setOf(lesson1, lesson2),
            questionType = null,
            difficulty = null,
            questionCount = 1,
            displayOrder = 2
        )

        val sampled = sampler.sampleQuestions(
            exam = exam,
            rules = listOf(broadRule, multiLessonRule),
            pinnedQuestions = emptyList(),
            activePool = listOf(q1, q2, q3),
            seenRootIds = emptySet(),
            appFlavor = AppFlavor.ADULTS,
            random = Random(11)
        )

        assertThat(sampled).hasSize(2)
        val rule2PickedId = sampled.first { it.questionOrder == 2 }.questionId
        assertThat(rule2PickedId).isIn(listOf(1L, 2L))
    }

    @Test
    fun `sampleQuestions resolves overlapping wildcard rules without greedy starvation across seeds`() {
        val exam = buildExam("20.00")
        val topic = QuestionTopic(id = 10L, level = level, name = "طقس")
        val q1 = candidate(1L, type = QuestionType.MULTIPLE_CHOICE_SINGLE, topicId = topic.id)
        val q2 = candidate(2L, type = QuestionType.TRUE_FALSE, topicId = topic.id)

        val ruleByTopic = ExamBlueprintRule(
            id = 1L,
            exam = exam,
            topic = topic,
            questionType = null,
            difficulty = null,
            questionCount = 1,
            displayOrder = 1
        )
        val ruleByType = ExamBlueprintRule(
            id = 2L,
            exam = exam,
            topic = null,
            questionType = QuestionType.MULTIPLE_CHOICE_SINGLE,
            difficulty = null,
            questionCount = 1,
            displayOrder = 2
        )

        for (seed in 1..20) {
            val sampled = sampler.sampleQuestions(
                exam = exam,
                rules = listOf(ruleByTopic, ruleByType),
                pinnedQuestions = emptyList(),
                activePool = listOf(q1, q2),
                seenRootIds = emptySet(),
                appFlavor = AppFlavor.ADULTS,
                random = Random(seed)
            )
            assertThat(sampled).hasSize(2)
            assertThat(sampled.map { it.questionId }).containsExactly(1L, 2L)
        }
    }

    @Test
    fun `ScoreDistributor distributes exact sum via Largest Remainder Method without zero clamping`() {
        val manyWeights = List(200) { BigDecimal.ONE }
        val distributed = ScoreDistributor.distribute(BigDecimal("1.00"), manyWeights)

        assertThat(distributed).hasSize(200)
        val sum = distributed.fold(BigDecimal.ZERO) { acc, value -> acc.add(value) }
        assertThat(sum).isEquivalentAccordingToCompareTo(BigDecimal("1.00"))
        assertThat(distributed.count { it.compareTo(BigDecimal("0.01")) == 0 }).isEqualTo(100)
        assertThat(distributed.count { it.compareTo(BigDecimal("0.00")) == 0 }).isEqualTo(100)

        val uneven = ScoreDistributor.distribute(
            BigDecimal("22.00"),
            listOf(BigDecimal("1.00"), BigDecimal("2.00"), BigDecimal("3.00"))
        )
        assertThat(uneven[0]).isEquivalentAccordingToCompareTo(BigDecimal("3.67"))
        assertThat(uneven[1]).isEquivalentAccordingToCompareTo(BigDecimal("7.33"))
        assertThat(uneven[2]).isEquivalentAccordingToCompareTo(BigDecimal("11.00"))
    }

    @Test
    fun `AppFlavorParser parses kids and adults headers safely`() {
        assertThat(AppFlavorParser.parse("KIDS")).isEqualTo(AppFlavor.KIDS)
        assertThat(AppFlavorParser.parse(" kids ")).isEqualTo(AppFlavor.KIDS)
        assertThat(AppFlavorParser.parse("ADULTS")).isEqualTo(AppFlavor.ADULTS)
        assertThat(AppFlavorParser.parse(null)).isEqualTo(AppFlavor.ADULTS)
        assertThat(AppFlavorParser.parse("unknown")).isEqualTo(AppFlavor.ADULTS)
    }
}
