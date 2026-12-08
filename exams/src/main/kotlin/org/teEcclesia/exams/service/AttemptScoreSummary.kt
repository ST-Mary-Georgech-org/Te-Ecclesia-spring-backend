package org.teEcclesia.exams.service

import org.teEcclesia.exams.entity.enums.SubmissionGradingStatus
import java.math.BigDecimal

data class AttemptScoreSummary(
    val gradingStatus: SubmissionGradingStatus,
    val autoGradedScore: BigDecimal,
    val manualGradedScore: BigDecimal?,
    val totalScore: BigDecimal?
)
