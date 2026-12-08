package org.teEcclesia.exams.engine

import org.teEcclesia.exams.entity.enums.AnswerGradingStatus
import java.math.BigDecimal

data class GradedAnswerResult(
    val answerText: String?,
    val selectedBoolean: Boolean?,
    val fileUrl: String?,
    val fileName: String?,
    val fileMimeType: String?,
    val fileSizeBytes: Long?,
    val audioDurationSeconds: Int?,
    val gradingStatus: AnswerGradingStatus,
    val isCorrect: Boolean?,
    val earnedPoints: BigDecimal?,
    val selections: List<GradedSelectionItem>
)
