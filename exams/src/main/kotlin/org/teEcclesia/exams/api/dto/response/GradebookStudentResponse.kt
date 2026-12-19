package org.teEcclesia.exams.api.dto.response

import org.teEcclesia.exams.entity.enums.AttemptEntrySource
import org.teEcclesia.exams.entity.enums.GradebookStudentStatus
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

data class GradebookStudentResponse(
    val studentId: UUID,
    val studentName: String,
    val studentCode: String?,
    val deaconsYearName: String?,
    val status: GradebookStudentStatus,
    val attemptId: UUID?,
    val entrySource: AttemptEntrySource?,
    val score: BigDecimal?,
    val maxScore: BigDecimal,
    val percentage: BigDecimal?,
    val passed: Boolean?,
    val graderNotes: String?,
    val startedAt: Instant?,
    val submittedAt: Instant?,
    val gradedAt: Instant?,
    val gradedByName: String?,
    val examResourceUrl: String?,
    val resourceLinkOpenedAt: Instant?,
    val resourceLinkCopiedAt: Instant?
)
