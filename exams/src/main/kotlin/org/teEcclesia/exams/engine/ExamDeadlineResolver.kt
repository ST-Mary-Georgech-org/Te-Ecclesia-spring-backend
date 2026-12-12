package org.teEcclesia.exams.engine

import org.springframework.stereotype.Component
import org.teEcclesia.exams.entity.Exam
import org.teEcclesia.exams.entity.ExamAttempt
import java.time.Instant

@Component
class ExamDeadlineResolver {

    fun resolveEffectiveDeadline(exam: Exam, attemptStartedAt: Instant): Instant =
        exam.durationMinutes?.let { attemptStartedAt.plusSeconds(it.toLong() * 60L) } ?: exam.endAt

    fun isNewAttemptAllowed(exam: Exam, now: Instant): Boolean =
        !now.isBefore(exam.startAt) && !now.isAfter(exam.endAt)

    fun isActiveAttemptResumable(exam: Exam, attempt: ExamAttempt, now: Instant): Boolean =
        !now.isAfter(resolveEffectiveDeadline(exam, attempt.startedAt))
}
