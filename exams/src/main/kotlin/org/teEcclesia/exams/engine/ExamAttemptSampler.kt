package org.teEcclesia.exams.engine

import org.springframework.stereotype.Component
import org.teEcclesia.exams.entity.Exam
import org.teEcclesia.exams.entity.ExamBlueprintRule
import org.teEcclesia.exams.entity.ExamPinnedQuestion
import org.teEcclesia.exams.entity.enums.AppFlavor
import org.teEcclesia.exams.entity.enums.QuestionType
import org.teEcclesia.exams.exception.ExamNoEligibleQuestionsForKidsException
import org.teEcclesia.exams.exception.ExamValidationException
import kotlin.random.Random

@Component
class ExamAttemptSampler {

    fun sampleQuestions(
        exam: Exam,
        rules: List<ExamBlueprintRule>,
        pinnedQuestions: List<ExamPinnedQuestion>,
        activePool: List<QuestionPoolCandidate>,
        seenRootIds: Set<Long>,
        appFlavor: AppFlavor,
        random: Random = Random.Default
    ): List<SampledAttemptQuestion> {
        val eligiblePool = activePool.filter { candidate ->
            candidate.isActive && (appFlavor != AppFlavor.KIDS || candidate.questionType != QuestionType.AUDIO_RECORDING)
        }
        val eligiblePinned = pinnedQuestions.filter { pinned ->
            appFlavor != AppFlavor.KIDS || pinned.question.questionType != QuestionType.AUDIO_RECORDING
        }
        val eligibleRules = rules.filter { rule ->
            rule.questionCount > 0 && (appFlavor != AppFlavor.KIDS || rule.questionType != QuestionType.AUDIO_RECORDING)
        }

        val usedQuestionIds = mutableSetOf<Long>()
        val pickedItems = mutableListOf<SampledPickedItem>()

        eligiblePinned.forEach { pinned ->
            if (usedQuestionIds.add(pinned.question.id)) {
                pickedItems.add(
                    SampledPickedItem(
                        questionId = pinned.question.id,
                        basePoints = pinned.question.basePoints,
                        displayOrder = pinned.displayOrder,
                        subOrder = 0,
                        isPinned = true
                    )
                )
            }
        }

        if (eligibleRules.isNotEmpty()) {
            val groupedBuckets = eligiblePool
                .filter { it.id !in usedQuestionIds }
                .groupBy { BlueprintBucketKey(it.topicId, it.lessonId, it.questionType, it.difficulty) }
                .entries
                .toList()

            val bucketKeys = groupedBuckets.map { it.key }
            val bucketQueues = groupedBuckets.map { (_, candidates) ->
                val (unseen, seen) = candidates.partition { candidate ->
                    val rootId = candidate.rootQuestionId ?: candidate.id
                    rootId !in seenRootIds
                }
                ArrayDeque(unseen.shuffled(random) + seen.shuffled(random))
            }

            val source = 0
            val ruleOffset = 1
            val bucketOffset = ruleOffset + eligibleRules.size
            val sink = bucketOffset + bucketKeys.size
            val graph = MaxFlowGraph(sink + 1)

            val ruleEdges = Array(eligibleRules.size) { mutableListOf<RuleBucketEdge>() }
            val ruleIndices = eligibleRules.indices.shuffled(random)

            ruleIndices.forEach { rIdx ->
                val rule = eligibleRules[rIdx]
                val rNode = ruleOffset + rIdx
                graph.addEdge(source, rNode, rule.questionCount)

                val ruleTopicId = rule.topic?.id
                val ruleLessonIds = rule.lessons.map { it.id }.toSet()

                bucketKeys.indices.shuffled(random).forEach { bIdx ->
                    val bucket = bucketKeys[bIdx]
                    val matchesTopic = ruleTopicId == null || ruleTopicId == bucket.topicId
                    val matchesLesson = ruleLessonIds.isEmpty() || (bucket.lessonId != null && bucket.lessonId in ruleLessonIds)
                    val matchesType = rule.questionType == null || rule.questionType == bucket.questionType
                    val matchesDifficulty = rule.difficulty == null || rule.difficulty == bucket.difficulty
                    if (matchesTopic && matchesLesson && matchesType && matchesDifficulty) {
                        val capacity = minOf(rule.questionCount, bucketQueues[bIdx].size)
                        if (capacity > 0) {
                            val edgeIndex = graph.addEdge(rNode, bucketOffset + bIdx, capacity)
                            ruleEdges[rIdx].add(RuleBucketEdge(bucketIndex = bIdx, edgeIndex = edgeIndex))
                        }
                    }
                }
            }

            bucketQueues.forEachIndexed { bIdx, queue ->
                if (queue.isNotEmpty()) {
                    graph.addEdge(bucketOffset + bIdx, sink, queue.size)
                }
            }

            val requiredTotal = eligibleRules.sumOf { it.questionCount.toLong() }
            val maxFlow = graph.maxFlow(source, sink)
            if (maxFlow < requiredTotal && appFlavor != AppFlavor.KIDS) {
                throw ExamValidationException("error.exam.insufficient_bank_questions")
            }

            eligibleRules.forEachIndexed { rIdx, rule ->
                val rNode = ruleOffset + rIdx
                var subOrder = 0
                ruleEdges[rIdx].forEach { edge ->
                    val assigned = graph.flowOn(rNode, edge.edgeIndex)
                    repeat(assigned) {
                        val candidate = bucketQueues[edge.bucketIndex].removeFirst()
                        usedQuestionIds.add(candidate.id)
                        pickedItems.add(
                            SampledPickedItem(
                                questionId = candidate.id,
                                basePoints = candidate.basePoints,
                                displayOrder = rule.displayOrder,
                                subOrder = subOrder++,
                                isPinned = false
                            )
                        )
                    }
                }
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
                compareBy<SampledPickedItem> { it.displayOrder }
                    .thenBy { !it.isPinned }
                    .thenBy { it.subOrder }
            )
        }

        val scaledPointsList = ScoreDistributor.distribute(
            totalScore = exam.totalScore,
            weights = finalOrdered.map { it.basePoints }
        )

        return finalOrdered.mapIndexed { index, item ->
            SampledAttemptQuestion(
                questionId = item.questionId,
                questionOrder = index + 1,
                basePointsSnapshot = item.basePoints,
                scaledPoints = scaledPointsList[index],
                optionsSeed = random.nextLong(),
                isPinned = item.isPinned
            )
        }
    }
}
