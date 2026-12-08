package org.teEcclesia.exams.repository.projection

import org.teEcclesia.exams.entity.enums.SubmissionGradingStatus

interface SubmissionStatusCountProjection {
    fun getGradingStatus(): SubmissionGradingStatus
    fun getCountValue(): Long
}
