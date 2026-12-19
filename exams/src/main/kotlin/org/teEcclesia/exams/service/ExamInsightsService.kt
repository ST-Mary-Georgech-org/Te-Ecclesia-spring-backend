package org.teEcclesia.exams.service

import org.springframework.data.domain.Page
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Pageable
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.teEcclesia.exams.api.dto.response.ExamInsightsResponse
import org.teEcclesia.exams.api.dto.response.GradebookStudentResponse
import org.teEcclesia.exams.api.dto.response.ScoreBucketResponse
import org.teEcclesia.exams.entity.enums.AttemptEntrySource
import org.teEcclesia.exams.entity.enums.ExamAttemptStatus
import org.teEcclesia.exams.entity.enums.GradebookSortOption
import org.teEcclesia.exams.entity.enums.GradebookStudentStatus
import org.teEcclesia.exams.entity.enums.SubmissionGradingStatus
import org.teEcclesia.exams.exception.ExamNotFoundException
import org.teEcclesia.exams.repository.ExamAttemptRepository
import org.teEcclesia.exams.repository.ExamRepository
import org.teEcclesia.exams.repository.projection.GradebookRowProjection
import org.teEcclesia.identity.entity.enums.UserStatus
import java.math.BigDecimal
import java.math.RoundingMode

@Service
class ExamInsightsService(
    private val examRepository: ExamRepository,
    private val examAttemptRepository: ExamAttemptRepository
) {

    @Transactional(readOnly = true)
    fun getExamInsights(examId: Long): ExamInsightsResponse {
        val exam = examRepository.findDetailedById(examId) ?: throw ExamNotFoundException()
        val targetYearIds = exam.targetYears.map { it.id }

        val eligibleCount = if (targetYearIds.isEmpty()) {
            0
        } else {
            examAttemptRepository.countEligibleStudentsForExam(
                examId = examId,
                levelId = exam.level.id,
                targetYearIds = targetYearIds,
                approvedStatus = UserStatus.APPROVED
            ).toInt()
        }

        val gradedStatuses = listOf(SubmissionGradingStatus.AUTO_GRADED, SubmissionGradingStatus.FULLY_GRADED)
        val counts = examAttemptRepository.findInsightsAttemptCounts(
            examId = examId,
            onlineSource = AttemptEntrySource.ONLINE_SUBMISSION,
            directSource = AttemptEntrySource.DIRECT_GRADE,
            submittedStatus = ExamAttemptStatus.SUBMITTED,
            inProgressStatus = ExamAttemptStatus.IN_PROGRESS,
            pendingStatus = SubmissionGradingStatus.PENDING_MANUAL_REVIEW,
            gradedStatuses = gradedStatuses
        )

        val scores = examAttemptRepository.findGradedScoresByExamIdOrderByScoreAsc(
            examId = examId,
            submittedStatus = ExamAttemptStatus.SUBMITTED,
            gradedStatuses = gradedStatuses
        )

        val passingScore = exam.passingScore
            ?: exam.totalScore.multiply(BigDecimal("0.50")).setScale(2, RoundingMode.HALF_UP)

        val gradedCount = counts.getGradedCount().toInt()
        val pendingReviewCount = counts.getPendingReviewCount().toInt()
        val inProgressCount = counts.getInProgressCount().toInt()
        val absentCount = counts.getAbsentCount().toInt()
        val notSubmittedCount = maxOf(0, eligibleCount - (gradedCount + pendingReviewCount + inProgressCount + absentCount))

        val averageScore: BigDecimal?
        val averagePercentage: BigDecimal?
        val medianScore: BigDecimal?
        val highestScore: BigDecimal?
        val lowestScore: BigDecimal?
        val passedCount: Int
        val failedCount: Int
        val passRatePercentage: BigDecimal?

        if (scores.isEmpty()) {
            averageScore = null
            averagePercentage = null
            medianScore = null
            highestScore = null
            lowestScore = null
            passedCount = 0
            failedCount = 0
            passRatePercentage = null
        } else {
            lowestScore = scores.first().setScale(2, RoundingMode.HALF_UP)
            highestScore = scores.last().setScale(2, RoundingMode.HALF_UP)
            val sum = scores.fold(BigDecimal.ZERO) { acc, s -> acc.add(s) }
            val countBd = BigDecimal(scores.size)
            averageScore = sum.divide(countBd, 2, RoundingMode.HALF_UP)
            averagePercentage = if (exam.totalScore > BigDecimal.ZERO) {
                averageScore.multiply(BigDecimal("100")).divide(exam.totalScore, 2, RoundingMode.HALF_UP)
            } else {
                BigDecimal.ZERO.setScale(2)
            }
            medianScore = if (scores.size % 2 == 1) {
                scores[scores.size / 2].setScale(2, RoundingMode.HALF_UP)
            } else {
                scores[scores.size / 2 - 1]
                    .add(scores[scores.size / 2])
                    .divide(BigDecimal("2"), 2, RoundingMode.HALF_UP)
            }
            passedCount = scores.count { it >= passingScore }
            failedCount = scores.size - passedCount
            passRatePercentage = BigDecimal(passedCount)
                .multiply(BigDecimal("100"))
                .divide(countBd, 2, RoundingMode.HALF_UP)
        }

        val scoreDistribution = buildScoreDistribution(scores, exam.totalScore)

        return ExamInsightsResponse(
            examId = exam.id,
            examTitle = exam.title,
            examType = exam.examType,
            levelName = exam.level.name,
            totalScore = exam.totalScore,
            passingScore = passingScore,
            usingDefaultPassingScore = exam.passingScore == null,
            resultsPublished = exam.resultsPublishedAt != null,
            resultsPublishedAt = exam.resultsPublishedAt,
            resultVisibilityMode = exam.resultVisibilityMode,
            showCorrectAnswers = exam.showCorrectAnswers,
            eligibleCount = eligibleCount,
            submittedOnlineCount = counts.getSubmittedOnlineCount().toInt(),
            directGradedCount = counts.getDirectGradedCount().toInt(),
            gradedCount = gradedCount,
            pendingReviewCount = pendingReviewCount,
            inProgressCount = inProgressCount,
            absentCount = absentCount,
            notSubmittedCount = notSubmittedCount,
            archivedCount = counts.getArchivedCount().toInt(),
            averageScore = averageScore,
            averagePercentage = averagePercentage,
            medianScore = medianScore,
            highestScore = highestScore,
            lowestScore = lowestScore,
            passedCount = passedCount,
            failedCount = failedCount,
            passRatePercentage = passRatePercentage,
            scoreDistribution = scoreDistribution
        )
    }

    @Transactional(readOnly = true)
    fun getExamGradebook(
        examId: Long,
        status: GradebookStudentStatus?,
        yearId: Long?,
        search: String?,
        sort: GradebookSortOption,
        pageable: Pageable
    ): Page<GradebookStudentResponse> {
        val exam = examRepository.findDetailedById(examId) ?: throw ExamNotFoundException()
        val targetYearIds = exam.targetYears.map { it.id }
        if (targetYearIds.isEmpty()) {
            return PageImpl(emptyList(), pageable, 0L)
        }

        val passingScore = exam.passingScore
            ?: exam.totalScore.multiply(BigDecimal("0.50")).setScale(2, RoundingMode.HALF_UP)
        val searchPattern = search?.trim()?.takeIf { it.isNotEmpty() }?.let { "%${it.lowercase()}%" } ?: ""

        val sanitizedPageable = PageRequest.of(pageable.pageNumber, pageable.pageSize)
        val page = examAttemptRepository.findGradebookRows(
            examId = examId,
            levelId = exam.level.id,
            targetYearIds = targetYearIds,
            approvedStatus = UserStatus.APPROVED,
            yearIdFilter = yearId ?: -1L,
            searchPattern = searchPattern,
            statusMode = toStatusMode(status),
            sortMode = toSortMode(sort),
            onlineSource = AttemptEntrySource.ONLINE_SUBMISSION,
            directSource = AttemptEntrySource.DIRECT_GRADE,
            submittedStatus = ExamAttemptStatus.SUBMITTED,
            inProgressStatus = ExamAttemptStatus.IN_PROGRESS,
            pendingStatus = SubmissionGradingStatus.PENDING_MANUAL_REVIEW,
            gradedStatuses = listOf(SubmissionGradingStatus.AUTO_GRADED, SubmissionGradingStatus.FULLY_GRADED),
            pageable = sanitizedPageable
        )

        return page.map { row ->
            val rowStatus = resolveGradebookStatus(row)
            val maxScore = row.getMaxPossibleScore() ?: exam.totalScore
            val score = if (rowStatus == GradebookStudentStatus.GRADED || rowStatus == GradebookStudentStatus.DIRECT_GRADED) {
                row.getTotalScore()
            } else {
                null
            }
            val percentage = if (score != null && maxScore > BigDecimal.ZERO) {
                score.multiply(BigDecimal("100")).divide(maxScore, 2, RoundingMode.HALF_UP)
            } else {
                null
            }
            val passed = score?.let { it >= passingScore }

            GradebookStudentResponse(
                studentId = row.getStudentId(),
                studentName = row.getStudentName(),
                studentCode = row.getStudentCode(),
                deaconsYearName = row.getDeaconsYearName(),
                status = rowStatus,
                attemptId = row.getAttemptId(),
                entrySource = row.getEntrySource(),
                score = score,
                maxScore = maxScore,
                percentage = percentage,
                passed = passed,
                graderNotes = row.getGraderNotes(),
                startedAt = row.getStartedAt(),
                submittedAt = row.getSubmittedAt(),
                gradedAt = row.getGradedAt(),
                gradedByName = row.getGradedByName(),
                examResourceUrl = exam.resourceUrl,
                resourceLinkOpenedAt = row.getResourceLinkOpenedAt(),
                resourceLinkCopiedAt = row.getResourceLinkCopiedAt()
            )
        }
    }

    private fun buildScoreDistribution(
        scores: List<BigDecimal>,
        totalScore: BigDecimal
    ): List<ScoreBucketResponse> {
        val bucketCounts = IntArray(5)
        for (score in scores) {
            val pct = if (totalScore > BigDecimal.ZERO) {
                score.multiply(BigDecimal("100")).divide(totalScore, 2, RoundingMode.HALF_UP).toDouble()
            } else {
                0.0
            }
            when {
                pct < 50.0 -> bucketCounts[0]++
                pct < 65.0 -> bucketCounts[1]++
                pct < 75.0 -> bucketCounts[2]++
                pct < 85.0 -> bucketCounts[3]++
                else -> bucketCounts[4]++
            }
        }

        val bands = listOf(
            Triple("0-49%", 0, 49),
            Triple("50-64%", 50, 64),
            Triple("65-74%", 65, 74),
            Triple("75-84%", 75, 84),
            Triple("85-100%", 85, 100)
        )
        val total = scores.size
        return bands.mapIndexed { index, (label, minPct, maxPct) ->
            val count = bucketCounts[index]
            val percentage = if (total == 0) {
                BigDecimal.ZERO.setScale(2)
            } else {
                BigDecimal(count).multiply(BigDecimal("100")).divide(BigDecimal(total), 2, RoundingMode.HALF_UP)
            }
            ScoreBucketResponse(
                label = label,
                minPercentage = minPct,
                maxPercentage = maxPct,
                count = count,
                percentage = percentage
            )
        }
    }

    private fun resolveGradebookStatus(row: GradebookRowProjection): GradebookStudentStatus {
        if (row.getAttemptId() == null) {
            return GradebookStudentStatus.NOT_SUBMITTED
        }
        if (row.getAbsentMarkedAt() != null) {
            return GradebookStudentStatus.ABSENT
        }
        if (row.getEntrySource() == AttemptEntrySource.DIRECT_GRADE) {
            return GradebookStudentStatus.DIRECT_GRADED
        }
        return when (row.getAttemptStatus()) {
            ExamAttemptStatus.IN_PROGRESS -> GradebookStudentStatus.IN_PROGRESS
            ExamAttemptStatus.SUBMITTED -> {
                if (row.getGradingStatus() == SubmissionGradingStatus.PENDING_MANUAL_REVIEW) {
                    GradebookStudentStatus.PENDING_MANUAL_REVIEW
                } else {
                    GradebookStudentStatus.GRADED
                }
            }
            null -> GradebookStudentStatus.NOT_SUBMITTED
        }
    }

    private fun toStatusMode(status: GradebookStudentStatus?): Int {
        return when (status) {
            null -> 0
            GradebookStudentStatus.GRADED -> 1
            GradebookStudentStatus.PENDING_MANUAL_REVIEW -> 2
            GradebookStudentStatus.DIRECT_GRADED -> 3
            GradebookStudentStatus.ABSENT -> 4
            GradebookStudentStatus.NOT_SUBMITTED -> 5
            GradebookStudentStatus.IN_PROGRESS -> 6
        }
    }

    private fun toSortMode(sort: GradebookSortOption): Int {
        return when (sort) {
            GradebookSortOption.NAME_ASC -> 0
            GradebookSortOption.SCORE_DESC -> 1
            GradebookSortOption.SCORE_ASC -> 2
            GradebookSortOption.STATUS -> 3
        }
    }
}
