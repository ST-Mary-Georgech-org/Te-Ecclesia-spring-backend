package org.teEcclesia.exams.engine

import org.teEcclesia.exams.exception.ExamValidationException
import java.math.BigDecimal
import java.math.RoundingMode

object ScoreDistributor {

    fun distribute(totalScore: BigDecimal, weights: List<BigDecimal>): List<BigDecimal> {
        if (weights.isEmpty()) {
            return emptyList()
        }
        if (totalScore <= BigDecimal.ZERO) {
            throw ExamValidationException("error.exam.invalid_total_score")
        }
        if (weights.any { it < BigDecimal.ZERO }) {
            throw ExamValidationException("error.exam.invalid_base_points")
        }
        val weightSum = weights.fold(BigDecimal.ZERO) { acc, weight -> acc.add(weight) }
        if (weightSum <= BigDecimal.ZERO) {
            throw ExamValidationException("error.exam.invalid_base_points")
        }

        val scaledTotal = totalScore.setScale(2, RoundingMode.HALF_UP)
        val totalCents = scaledTotal.movePointRight(2).longValueExact()
        val totalCentsDecimal = BigDecimal.valueOf(totalCents)

        val floorCents = LongArray(weights.size)
        val remainders = Array<BigDecimal>(weights.size) { BigDecimal.ZERO }
        var floorSum = 0L

        for (i in weights.indices) {
            val parts = weights[i].multiply(totalCentsDecimal).divideAndRemainder(weightSum)
            val floorValue = parts[0].longValueExact()
            floorCents[i] = floorValue
            remainders[i] = parts[1]
            floorSum += floorValue
        }

        val remainingCents = (totalCents - floorSum).toInt()
        if (remainingCents > 0) {
            val rankedIndices = weights.indices.sortedWith(
                compareByDescending<Int> { remainders[it] }
                    .thenByDescending { it }
            )
            for (k in 0 until remainingCents) {
                floorCents[rankedIndices[k]] += 1L
            }
        }

        return floorCents.map { cents -> BigDecimal.valueOf(cents, 2) }
    }
}
