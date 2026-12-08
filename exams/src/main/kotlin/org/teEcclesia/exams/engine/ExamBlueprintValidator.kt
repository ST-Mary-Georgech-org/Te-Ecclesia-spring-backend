package org.teEcclesia.exams.engine

import org.springframework.stereotype.Component
import org.teEcclesia.exams.exception.BankQuestionNotFoundException
import org.teEcclesia.exams.exception.ExamValidationException
import java.math.BigDecimal

@Component
class ExamBlueprintValidator {

    fun validate(
        levelId: Long,
        totalScore: BigDecimal,
        rules: List<BlueprintRuleInput>,
        pinnedQuestions: List<PinnedQuestionInput>,
        activeLevelQuestions: List<QuestionPoolCandidate>
    ) {
        if (totalScore <= BigDecimal.ZERO) {
            throw ExamValidationException("error.exam.invalid_total_score")
        }
        if (rules.isEmpty() && pinnedQuestions.isEmpty()) {
            throw ExamValidationException("error.exam.invalid_blueprint")
        }

        if (rules.any { it.questionCount <= 0 }) {
            throw ExamValidationException("error.exam.invalid_blueprint")
        }

        val ruleKeys = rules.map { BlueprintRuleKey(it.topicId, it.lessonIds, it.questionType, it.difficulty) }
        if (ruleKeys.toSet().size != ruleKeys.size) {
            throw ExamValidationException("error.exam.duplicate_blueprint_rule")
        }

        val pinnedIds = pinnedQuestions.map { it.questionId }
        val pinnedIdSet = pinnedIds.toSet()
        if (pinnedIdSet.size != pinnedIds.size) {
            throw ExamValidationException("error.exam.duplicate_pinned_question")
        }

        val activeById = activeLevelQuestions
            .filter { it.isActive && it.levelId == levelId }
            .associateBy { it.id }
        pinnedIds.forEach { pinnedId ->
            if (!activeById.containsKey(pinnedId)) {
                throw BankQuestionNotFoundException()
            }
        }

        if (rules.isEmpty()) return

        val remainingBuckets = activeById.values
            .filter { it.id !in pinnedIdSet }
            .groupingBy { BlueprintBucketKey(it.topicId, it.lessonId, it.questionType, it.difficulty) }
            .eachCount()
            .entries
            .toList()

        val source = 0
        val ruleOffset = 1
        val bucketOffset = ruleOffset + rules.size
        val sink = bucketOffset + remainingBuckets.size
        val graph = MaxFlowGraph(sink + 1)

        rules.forEachIndexed { rIdx, rule ->
            val rNode = ruleOffset + rIdx
            graph.addEdge(source, rNode, rule.questionCount)
            remainingBuckets.forEachIndexed { bIdx, (bucket, count) ->
                val matchesTopic = rule.topicId == null || rule.topicId == bucket.topicId
                val matchesLesson = rule.lessonIds.isEmpty() || (bucket.lessonId != null && bucket.lessonId in rule.lessonIds)
                val matchesType = rule.questionType == null || rule.questionType == bucket.questionType
                val matchesDifficulty = rule.difficulty == null || rule.difficulty == bucket.difficulty
                if (matchesTopic && matchesLesson && matchesType && matchesDifficulty) {
                    graph.addEdge(rNode, bucketOffset + bIdx, minOf(rule.questionCount, count))
                }
            }
        }

        remainingBuckets.forEachIndexed { bIdx, (_, count) ->
            if (count > 0) {
                graph.addEdge(bucketOffset + bIdx, sink, count)
            }
        }

        val requiredTotal = rules.sumOf { it.questionCount.toLong() }
        val maxFlow = graph.maxFlow(source, sink)
        if (maxFlow < requiredTotal) {
            throw ExamValidationException("error.exam.insufficient_bank_questions")
        }
    }
}
