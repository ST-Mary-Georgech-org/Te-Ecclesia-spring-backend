package org.teEcclesia.exams.repository.projection

import java.time.Instant

interface AdminExamSummaryProjection {
    fun getId(): Long
    fun getTitle(): String
    fun getDescription(): String?
    fun getStartAt(): Instant
    fun getEndAt(): Instant
}
