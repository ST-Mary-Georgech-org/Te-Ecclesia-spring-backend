package org.teEcclesia.exams.repository.projection

interface InsightsAttemptCountsProjection {
    fun getSubmittedOnlineCount(): Long
    fun getDirectGradedCount(): Long
    fun getGradedCount(): Long
    fun getPendingReviewCount(): Long
    fun getInProgressCount(): Long
    fun getAbsentCount(): Long
    fun getArchivedCount(): Long
}
