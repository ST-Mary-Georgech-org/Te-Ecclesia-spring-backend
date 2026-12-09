package org.teEcclesia.exams.api.dto.response

import org.teEcclesia.exams.entity.enums.ResultVisibilityMode
import java.time.Instant

data class ExamResultReleaseStatusResponse(
    val examId: Long,
    val resultsPublishedAt: Instant?,
    val resultVisibilityMode: ResultVisibilityMode,
    val showCorrectAnswers: Boolean,
    val pendingReviewCount: Long,
    val notifiedStudentsCount: Int
)
