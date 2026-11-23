package org.teEcclesia.exams.api.dto.response

import java.time.Instant
import java.util.UUID

data class ExamSubmissionResponse(
    val submissionId: UUID,
    val examId: Long,
    val submittedAt: Instant
)

