package org.teEcclesia.exams.engine

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType
import org.teEcclesia.exams.exception.BankQuestionNotFoundException
import org.teEcclesia.exams.exception.ExamValidationException
import java.math.BigDecimal

class ExamBlueprintValidatorTest {

    private val validator = ExamBlueprintValidator()
    private val topicRitesId = 10L
    private val topicHymnsId = 11L
    private val lesson1Id = 101L
    private val lesson2Id = 102L

    private fun q(
        id: Long,
        topicId: Long? = topicRitesId,
        type: QuestionType = QuestionType.MULTIPLE_CHOICE_SINGLE,
        difficulty: QuestionDifficulty = QuestionDifficulty.MEDIUM,
        lessonId: Long? = null
    ): QuestionPoolCandidate {
        return QuestionPoolCandidate(
            id = id,
            levelId = 1L,
            topicId = topicId,
            lessonId = lessonId,
            questionType = type,
            difficulty = difficulty,
            basePoints = BigDecimal.ONE,
            rootQuestionId = null,
            isActive = true
        )
    }

    @Test
    fun `validate succeeds when pinned questions do not starve blueprint rules`() {
        val pool = listOf(q(1L, topicRitesId), q(2L, topicRitesId), q(3L, topicHymnsId))
        validator.validate(
            levelId = 1L,
            totalScore = BigDecimal("40.00"),
            rules = listOf(
                BlueprintRuleInput(
                    topicId = topicRitesId,
                    questionType = QuestionType.MULTIPLE_CHOICE_SINGLE,
                    difficulty = QuestionDifficulty.MEDIUM,
                    questionCount = 1,
                    displayOrder = 2
                )
            ),
            pinnedQuestions = listOf(PinnedQuestionInput(questionId = 1L, displayOrder = 1)),
            activeLevelQuestions = pool
        )
    }

    @Test
    fun `validate fails when pinned question consumes only available question in bucket`() {
        val pool = listOf(q(1L, topicRitesId))
        assertThrows<ExamValidationException> {
            validator.validate(
                levelId = 1L,
                totalScore = BigDecimal("20.00"),
                rules = listOf(
                    BlueprintRuleInput(
                        topicId = topicRitesId,
                        questionType = QuestionType.MULTIPLE_CHOICE_SINGLE,
                        difficulty = QuestionDifficulty.MEDIUM,
                        questionCount = 1,
                        displayOrder = 2
                    )
                ),
                pinnedQuestions = listOf(PinnedQuestionInput(questionId = 1L, displayOrder = 1)),
                activeLevelQuestions = pool
            )
        }
    }

    @Test
    fun `validate performs two-pass check so specific topic rule does not overlap wildcard count`() {
        val pool = listOf(q(1L, topicRitesId), q(2L, topicHymnsId))
        assertThrows<ExamValidationException> {
            validator.validate(
                levelId = 1L,
                totalScore = BigDecimal("20.00"),
                rules = listOf(
                    BlueprintRuleInput(topicRitesId, emptySet(), QuestionType.MULTIPLE_CHOICE_SINGLE, QuestionDifficulty.MEDIUM, 1, 1),
                    BlueprintRuleInput(null, emptySet(), QuestionType.MULTIPLE_CHOICE_SINGLE, QuestionDifficulty.MEDIUM, 2, 2)
                ),
                pinnedQuestions = emptyList(),
                activeLevelQuestions = pool
            )
        }
    }

    @Test
    fun `validate rejects duplicate rules`() {
        val pool = listOf(q(1L), q(2L), q(3L))
        assertThrows<ExamValidationException> {
            validator.validate(
                levelId = 1L,
                totalScore = BigDecimal("10.00"),
                rules = listOf(
                    BlueprintRuleInput(topicRitesId, emptySet(), QuestionType.MULTIPLE_CHOICE_SINGLE, QuestionDifficulty.MEDIUM, 1, 1),
                    BlueprintRuleInput(topicRitesId, emptySet(), QuestionType.MULTIPLE_CHOICE_SINGLE, QuestionDifficulty.MEDIUM, 1, 2)
                ),
                pinnedQuestions = emptyList(),
                activeLevelQuestions = pool
            )
        }
    }

    @Test
    fun `validate throws BankQuestionNotFoundException for missing pinned question`() {
        assertThrows<BankQuestionNotFoundException> {
            validator.validate(
                levelId = 1L,
                totalScore = BigDecimal("10.00"),
                rules = emptyList(),
                pinnedQuestions = listOf(PinnedQuestionInput(999L, 1)),
                activeLevelQuestions = listOf(q(1L))
            )
        }
    }

    @Test
    fun `validate supports wildcard questionType and wildcard difficulty`() {
        val pool = listOf(
            q(1L, topicRitesId, QuestionType.MULTIPLE_CHOICE_SINGLE, QuestionDifficulty.EASY),
            q(2L, topicRitesId, QuestionType.TRUE_FALSE, QuestionDifficulty.HARD)
        )
        validator.validate(
            levelId = 1L,
            totalScore = BigDecimal("20.00"),
            rules = listOf(
                BlueprintRuleInput(
                    topicId = topicRitesId,
                    questionType = null,
                    difficulty = null,
                    questionCount = 2,
                    displayOrder = 1
                )
            ),
            pinnedQuestions = emptyList(),
            activeLevelQuestions = pool
        )
    }

    @Test
    fun `validate handles overlapping wildcard rules with max flow matching`() {
        val pool = listOf(
            q(1L, topicRitesId, QuestionType.MULTIPLE_CHOICE_SINGLE, QuestionDifficulty.EASY),
            q(2L, topicHymnsId, QuestionType.TRUE_FALSE, QuestionDifficulty.HARD)
        )
        validator.validate(
            levelId = 1L,
            totalScore = BigDecimal("20.00"),
            rules = listOf(
                BlueprintRuleInput(topicRitesId, emptySet(), null, null, 1, 1),
                BlueprintRuleInput(null, emptySet(), QuestionType.TRUE_FALSE, null, 1, 2)
            ),
            pinnedQuestions = emptyList(),
            activeLevelQuestions = pool
        )

        assertThrows<ExamValidationException> {
            validator.validate(
                levelId = 1L,
                totalScore = BigDecimal("20.00"),
                rules = listOf(
                    BlueprintRuleInput(topicRitesId, emptySet(), null, null, 1, 1),
                    BlueprintRuleInput(null, emptySet(), QuestionType.MULTIPLE_CHOICE_SINGLE, null, 1, 2)
                ),
                pinnedQuestions = emptyList(),
                activeLevelQuestions = pool
            )
        }
    }

    @Test
    fun `validate handles multi-lesson and overlapping lesson rules with max flow matching`() {
        val pool = listOf(
            q(1L, topicRitesId, QuestionType.MULTIPLE_CHOICE_SINGLE, QuestionDifficulty.EASY, lessonId = lesson1Id),
            q(2L, topicRitesId, QuestionType.MULTIPLE_CHOICE_SINGLE, QuestionDifficulty.EASY, lessonId = lesson2Id)
        )
        validator.validate(
            levelId = 1L,
            totalScore = BigDecimal("20.00"),
            rules = listOf(
                BlueprintRuleInput(topicRitesId, setOf(lesson1Id, lesson2Id), null, null, 1, 1),
                BlueprintRuleInput(topicRitesId, setOf(lesson2Id), null, null, 1, 2)
            ),
            pinnedQuestions = emptyList(),
            activeLevelQuestions = pool
        )

        val onlyLesson1Pool = listOf(
            q(1L, topicRitesId, QuestionType.MULTIPLE_CHOICE_SINGLE, QuestionDifficulty.EASY, lessonId = lesson1Id),
            q(2L, topicRitesId, QuestionType.MULTIPLE_CHOICE_SINGLE, QuestionDifficulty.EASY, lessonId = lesson1Id)
        )
        assertThrows<ExamValidationException> {
            validator.validate(
                levelId = 1L,
                totalScore = BigDecimal("20.00"),
                rules = listOf(
                    BlueprintRuleInput(topicRitesId, setOf(lesson1Id, lesson2Id), null, null, 1, 1),
                    BlueprintRuleInput(topicRitesId, setOf(lesson2Id), null, null, 1, 2)
                ),
                pinnedQuestions = emptyList(),
                activeLevelQuestions = onlyLesson1Pool
            )
        }
    }

    @Test
    fun `validate guards against Int overflow when summing rule questionCounts`() {
        val pool = listOf(q(1L, topicRitesId), q(2L, topicHymnsId))
        assertThrows<ExamValidationException> {
            validator.validate(
                levelId = 1L,
                totalScore = BigDecimal("20.00"),
                rules = listOf(
                    BlueprintRuleInput(topicRitesId, emptySet(), null, null, Int.MAX_VALUE, 1),
                    BlueprintRuleInput(topicHymnsId, emptySet(), null, null, Int.MAX_VALUE, 2)
                ),
                pinnedQuestions = emptyList(),
                activeLevelQuestions = pool
            )
        }
    }
}
