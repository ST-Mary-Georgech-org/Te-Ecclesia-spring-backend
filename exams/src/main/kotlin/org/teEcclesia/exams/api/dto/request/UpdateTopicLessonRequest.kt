package org.teEcclesia.exams.api.dto.request

import jakarta.validation.constraints.Min
import jakarta.validation.constraints.Size

data class UpdateTopicLessonRequest(
    @field:Min(1)
    val lessonNumber: Int,

    @field:Size(max = 160)
    val title: String?
)
