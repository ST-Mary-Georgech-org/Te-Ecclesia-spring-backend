package org.teEcclesia.exams.api.dto.request

import jakarta.validation.Valid
import org.teEcclesia.exams.entity.enums.ExamSubmissionReason
import java.time.Instant

data class SubmitExamRequest(
    @field:Valid
    val answers: List<SubmitAnswerRequest>,
    val submissionReason: ExamSubmissionReason,
    val submittedAt: Instant?,
    val resourceLinkOpenedAt: Instant?,
    val resourceLinkCopiedAt: Instant?
)
