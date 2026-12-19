package org.teEcclesia.exams.util

import java.time.Duration
import java.time.Instant

object ExamDurationFormatter {

    fun formatElapsedDuration(startedAt: Instant?, submittedAt: Instant?): String {
        if (startedAt == null || submittedAt == null) return ""
        val totalSeconds = Duration.between(startedAt, submittedAt).seconds.coerceAtLeast(0L)
        val days = totalSeconds / 86400
        val hours = (totalSeconds % 86400) / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        val parts = mutableListOf<String>()
        if (days > 0) parts.add("$days يوم")
        if (hours > 0) parts.add("$hours ساعة")
        if (minutes > 0) parts.add("$minutes دقيقة")
        if (days == 0L && (seconds > 0 || parts.isEmpty())) parts.add("$seconds ثانية")
        return parts.joinToString(" و ")
    }
}
