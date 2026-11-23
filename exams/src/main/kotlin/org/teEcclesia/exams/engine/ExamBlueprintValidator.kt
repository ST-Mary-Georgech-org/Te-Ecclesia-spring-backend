package org.teEcclesia.exams.engine

import org.springframework.stereotype.Component
import org.teEcclesia.exams.entity.QuestionBank
import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType
import org.teEcclesia.exams.exception.BankQuestionNotFoundException
import org.teEcclesia.exams.exception.ExamValidationException
import java.math.BigDecimal

@Component
class ExamBlueprintValidator {

    private data class BucketKey(
        val topicId: Long?,
        val questionType: QuestionType,
        val difficulty: QuestionDifficulty
    )

    private data class RuleKey(
        val topicId: Long?,
        val questionType: QuestionType?,
        val difficulty: QuestionDifficulty?
    )

    private class FlowEdge(
        val to: Int,
        val rev: Int,
        var capacity: Int
    )

    fun validate(
        levelId: Long,
        totalScore: BigDecimal,
        rules: List<BlueprintRuleInput>,
        pinnedQuestions: List<PinnedQuestionInput>,
        activeLevelQuestions: List<QuestionBank>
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

        val ruleKeys = rules.map { RuleKey(it.topicId, it.questionType, it.difficulty) }
        if (ruleKeys.toSet().size != ruleKeys.size) {
            throw ExamValidationException("error.exam.duplicate_blueprint_rule")
        }

        val pinnedIds = pinnedQuestions.map { it.questionId }
        val pinnedIdSet = pinnedIds.toSet()
        if (pinnedIdSet.size != pinnedIds.size) {
            throw ExamValidationException("error.exam.duplicate_pinned_question")
        }

        val activeById = activeLevelQuestions.filter { it.isActive && it.level.id == levelId }.associateBy { it.id }
        pinnedIds.forEach { pinnedId ->
            if (!activeById.containsKey(pinnedId)) {
                throw BankQuestionNotFoundException()
            }
        }

        if (rules.isEmpty()) return

        val remainingBuckets = activeById.values
            .filter { it.id !in pinnedIdSet }
            .groupingBy { BucketKey(it.topic?.id, it.questionType, it.difficulty) }
            .eachCount()
            .entries
            .toList()

        val source = 0
        val ruleOffset = 1
        val bucketOffset = ruleOffset + rules.size
        val sink = bucketOffset + remainingBuckets.size
        val graph = Array(sink + 1) { mutableListOf<FlowEdge>() }

        fun addEdge(from: Int, to: Int, capacity: Int) {
            val forward = FlowEdge(to = to, rev = graph[to].size, capacity = capacity)
            val backward = FlowEdge(to = from, rev = graph[from].size, capacity = 0)
            graph[from].add(forward)
            graph[to].add(backward)
        }

        rules.forEachIndexed { rIdx, rule ->
            val rNode = ruleOffset + rIdx
            addEdge(source, rNode, rule.questionCount)
            remainingBuckets.forEachIndexed { bIdx, (bucket, _) ->
                val matchesTopic = rule.topicId == null || rule.topicId == bucket.topicId
                val matchesType = rule.questionType == null || rule.questionType == bucket.questionType
                val matchesDifficulty = rule.difficulty == null || rule.difficulty == bucket.difficulty
                if (matchesTopic && matchesType && matchesDifficulty) {
                    addEdge(rNode, bucketOffset + bIdx, Int.MAX_VALUE)
                }
            }
        }

        remainingBuckets.forEachIndexed { bIdx, (_, count) ->
            if (count > 0) {
                addEdge(bucketOffset + bIdx, sink, count)
            }
        }

        val requiredTotal = rules.sumOf { it.questionCount }
        val maxFlow = computeMaxFlow(graph, source, sink)
        if (maxFlow < requiredTotal) {
            throw ExamValidationException("error.exam.insufficient_bank_questions")
        }
    }

    private fun computeMaxFlow(
        graph: Array<MutableList<FlowEdge>>,
        source: Int,
        sink: Int
    ): Int {
        var totalFlow = 0
        val parentNode = IntArray(graph.size)
        val parentEdge = IntArray(graph.size)

        while (true) {
            parentNode.fill(-1)
            parentNode[source] = source
            val queue = ArrayDeque<Int>()
            queue.add(source)

            while (queue.isNotEmpty() && parentNode[sink] == -1) {
                val current = queue.removeFirst()
                val edges = graph[current]
                for (i in edges.indices) {
                    val edge = edges[i]
                    if (parentNode[edge.to] == -1 && edge.capacity > 0) {
                        parentNode[edge.to] = current
                        parentEdge[edge.to] = i
                        queue.add(edge.to)
                    }
                }
            }

            if (parentNode[sink] == -1) break

            var pathFlow = Int.MAX_VALUE
            var v = sink
            while (v != source) {
                val u = parentNode[v]
                val edge = graph[u][parentEdge[v]]
                pathFlow = minOf(pathFlow, edge.capacity)
                v = u
            }

            v = sink
            while (v != source) {
                val u = parentNode[v]
                val edge = graph[u][parentEdge[v]]
                edge.capacity -= pathFlow
                graph[v][edge.rev].capacity += pathFlow
                v = u
            }

            totalFlow += pathFlow
        }

        return totalFlow
    }
}
