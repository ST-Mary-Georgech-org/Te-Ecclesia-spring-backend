package org.teEcclesia.exams.engine

import org.springframework.stereotype.Component
import org.teEcclesia.exams.entity.Exam
import org.teEcclesia.exams.entity.ExamBlueprintRule
import org.teEcclesia.exams.entity.ExamPinnedQuestion
import org.teEcclesia.exams.entity.QuestionBank
import org.teEcclesia.exams.entity.enums.AppFlavor
import org.teEcclesia.exams.entity.enums.QuestionType
import org.teEcclesia.exams.exception.ExamNoEligibleQuestionsForKidsException
import org.teEcclesia.exams.exception.ExamValidationException
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.collections.filter
import kotlin.random.Random

@Component
class ExamAttemptSampler {

    private data class PickedItem(
        val question: QuestionBank,
        val displayOrder: Int,
        val subOrder: Int,
        val isPinned: Boolean
    )

    fun sampleQuestions(
        exam: Exam,
        rules: List<ExamBlueprintRule>,
        pinnedQuestions: List<ExamPinnedQuestion>,
        activePool: List<QuestionBank>,
        seenRootIds: Set<Long>,
        appFlavor: AppFlavor,
        random: Random = Random.Default
    ): List<SampledAttemptQuestion> {
        val eligiblePool = activePool.filter { question ->
            question.isActive && (appFlavor != AppFlavor.KIDS || question.questionType != QuestionType.AUDIO_RECORDING)
        }
        val eligiblePinned = pinnedQuestions.filter { pinned ->
            appFlavor != AppFlavor.KIDS || pinned.question.questionType != QuestionType.AUDIO_RECORDING
        }
        val eligibleRules = rules.filter { rule ->
            appFlavor != AppFlavor.KIDS || rule.questionType != QuestionType.AUDIO_RECORDING
        }

        val usedQuestionIds = mutableSetOf<Long>()
        val pickedItems = mutableListOf<PickedItem>()

        eligiblePinned.forEach { pinned ->
            if (usedQuestionIds.add(pinned.question.id)) {
                pickedItems.add(
                    PickedItem(
                        question = pinned.question,
                        displayOrder = pinned.displayOrder,
                        subOrder = 0,
                        isPinned = true
                    )
                )
            }
        }

        val orderedRulesForSampling = eligibleRules.sortedWith(
            compareByDescending<ExamBlueprintRule> {
                (if (it.topic != null) 1 else 0) +
                    (if (it.questionType != null) 1 else 0) +
                    (if (it.difficulty != null) 1 else 0)
            }
                .thenBy { it.displayOrder }
                .thenBy { it.id }
        )

        orderedRulesForSampling.forEach { rule ->
            val ruleTopicId = rule.topic?.id
            val candidates = eligiblePool.filter { q ->
                q.id !in usedQuestionIds &&
                    (rule.questionType == null || q.questionType == rule.questionType) &&
                    (rule.difficulty == null || q.difficulty == rule.difficulty) &&
                    (ruleTopicId == null || q.topic?.id == ruleTopicId)
            }
            if (candidates.size < rule.questionCount && appFlavor != AppFlavor.KIDS) {
                throw ExamValidationException("error.exam.insufficient_bank_questions")
            }

            val (unseen, seen) = candidates.partition { candidate ->
                val rootId = candidate.rootQuestionId ?: candidate.id
                rootId !in seenRootIds
            }

            val orderedCandidates = unseen.shuffled(random) + seen.shuffled(random)
            val chosen = orderedCandidates.take(rule.questionCount)
            chosen.forEachIndexed { index, question ->
                usedQuestionIds.add(question.id)
                pickedItems.add(
                    PickedItem(
                        question = question,
                        displayOrder = rule.displayOrder,
                        subOrder = index,
                        isPinned = false
                    )
                )
            }
        }

        if (pickedItems.isEmpty()) {
            if (appFlavor == AppFlavor.KIDS) {
                throw ExamNoEligibleQuestionsForKidsException()
            }
            throw ExamValidationException("error.exam.empty_questions")
        }

        val finalOrdered = if (exam.shuffleQuestions) {
            pickedItems.shuffled(random)
        } else {
            pickedItems.sortedWith(
                compareBy<PickedItem> { it.displayOrder }
                    .thenBy { !it.isPinned }
                    .thenBy { it.subOrder }
            )
        }

        val rawBaseSum = finalOrdered.fold(BigDecimal.ZERO) { acc, item ->
            acc.add(item.question.basePoints)
        }
        if (rawBaseSum <= BigDecimal.ZERO) {
            throw ExamValidationException("error.exam.invalid_base_points")
        }

        var runningScaledSum = BigDecimal.ZERO
        return finalOrdered.mapIndexed { index, item ->
            val basePoints = item.question.basePoints
            val scaledPoints = if (index == finalOrdered.lastIndex) {
                exam.totalScore.subtract(runningScaledSum).max(BigDecimal.ZERO)
            } else {
                val computed = basePoints
                    .multiply(exam.totalScore)
                    .divide(rawBaseSum, 2, RoundingMode.HALF_UP)
                runningScaledSum = runningScaledSum.add(computed)
                computed
            }

            SampledAttemptQuestion(
                question = item.question,
                questionOrder = index + 1,
                basePointsSnapshot = basePoints,
                scaledPoints = scaledPoints,
                optionsSeed = random.nextLong(),
                isPinned = item.isPinned
            )
        }
    }
}
