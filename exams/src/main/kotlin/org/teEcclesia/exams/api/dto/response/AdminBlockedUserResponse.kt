package org.teEcclesia.exams.api.dto.response

import java.util.UUID

data class AdminBlockedUserResponse(
    val id: UUID,
    val name: String,
    val code: String?,
    val imageUrl: String?,
    val deaconsSchoolLevelName: String?,
    val deaconsSchoolYearName: String?
)
