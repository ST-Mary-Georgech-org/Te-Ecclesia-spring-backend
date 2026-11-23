package org.teEcclesia.exams.engine

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.teEcclesia.exams.entity.QuestionBank
import org.teEcclesia.exams.entity.QuestionTopic
import org.teEcclesia.exams.entity.UserTestHelper
import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType
import org.teEcclesia.exams.exception.BankQuestionNotFoundException
import org.teEcclesia.exams.exception.ExamValidationException
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolLevel
import java.math.BigDecimal

class ExamBlueprintValidatorTest {

    private val validator = ExamBlueprintValidator()
    private val level = DeaconsSchoolLevel(id = 1L, name = "Level 1")
    private val topicRites = QuestionTopic(id = 10L, level = level, name = "طقس")
    private val topicHymns = QuestionTopic(id = 11L, level = level, name = "ألحان")
    private val creator = UserTestHelper.adminUser()

    private fun q(
        id: Long,
        topic: QuestionTopic? = topicRites,
        type: QuestionType = QuestionType.MULTIPLE_CHOICE_SINGLE,
        difficulty: QuestionDifficulty = QuestionDifficulty.MEDIUM
    ): QuestionBank {
        return QuestionBank(
            id = id,
            level = level,
            topic = topic,
            questionType = type,
            difficulty = difficulty,
            questionText = "Question $id",
            basePoints = BigDecimal.ONE,
            createdBy = creator
        )
    }

    @Test
    fun `validate succeeds when pinned questions do not starve blueprint rules`() {
        val pool = listOf(q(1L, topicRites), q(2L, topicRites), q(3L, topicHymns))
        validator.validate(
            levelId = 1L,
            totalScore = BigDecimal("40.00"),
            rules = listOf(
                BlueprintRuleInput(
                    topicId = 10L,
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
        val pool = listOf(q(1L, topicRites))
        assertThrows<ExamValidationException> {
            validator.validate(
                levelId = 1L,
                totalScore = BigDecimal("20.00"),
                rules = listOf(
                    BlueprintRuleInput(
                        topicId = 10L,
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
        val pool = listOf(q(1L, topicRites), q(2L, topicHymns))
        assertThrows<ExamValidationException> {
            validator.validate(
                levelId = 1L,
                totalScore = BigDecimal("20.00"),
                rules = listOf(
                    BlueprintRuleInput(10L, QuestionType.MULTIPLE_CHOICE_SINGLE, QuestionDifficulty.MEDIUM, 1, 1),
                    BlueprintRuleInput(null, QuestionType.MULTIPLE_CHOICE_SINGLE, QuestionDifficulty.MEDIUM, 2, 2)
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
                    BlueprintRuleInput(10L, QuestionType.MULTIPLE_CHOICE_SINGLE, QuestionDifficulty.MEDIUM, 1, 1),
                    BlueprintRuleInput(10L, QuestionType.MULTIPLE_CHOICE_SINGLE, QuestionDifficulty.MEDIUM, 1, 2)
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
            q(1L, topicRites, QuestionType.MULTIPLE_CHOICE_SINGLE, QuestionDifficulty.EASY),
            q(2L, topicRites, QuestionType.TRUE_FALSE, QuestionDifficulty.HARD)
        )
        validator.validate(
            levelId = 1L,
            totalScore = BigDecimal("20.00"),
            rules = listOf(
                BlueprintRuleInput(
                    topicId = 10L,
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
            q(1L, topicRites, QuestionType.MULTIPLE_CHOICE_SINGLE, QuestionDifficulty.EASY),
            q(2L, topicHymns, QuestionType.TRUE_FALSE, QuestionDifficulty.HARD)
        )
        validator.validate(
            levelId = 1L,
            totalScore = BigDecimal("20.00"),
            rules = listOf(
                BlueprintRuleInput(10L, null, null, 1, 1),
                BlueprintRuleInput(null, QuestionType.TRUE_FALSE, null, 1, 2)
            ),
            pinnedQuestions = emptyList(),
            activeLevelQuestions = pool
        )

        assertThrows<ExamValidationException> {
            validator.validate(
                levelId = 1L,
                totalScore = BigDecimal("20.00"),
                rules = listOf(
                    BlueprintRuleInput(10L, null, null, 1, 1),
                    BlueprintRuleInput(null, QuestionType.MULTIPLE_CHOICE_SINGLE, null, 1, 2)
                ),
                pinnedQuestions = emptyList(),
                activeLevelQuestions = pool
            )
        }
    }
}
