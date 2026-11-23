package org.teEcclesia.exams.repository.projection

interface ExamSubmissionStatsProjection {
    fun getExamId(): Long
    fun getSubmissionCount(): Long
    fun getPendingReviewCount(): Long
}
