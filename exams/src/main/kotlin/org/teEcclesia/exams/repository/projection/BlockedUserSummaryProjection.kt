package org.teEcclesia.exams.repository.projection

import java.util.UUID

interface BlockedUserSummaryProjection {
    fun getId(): UUID
    fun getFirstName(): String
    fun getSecondName(): String
    fun getThirdName(): String
    fun getLastName(): String
    fun getCode(): String?
    fun getImageUrl(): String?
    fun getDeaconsSchoolLevelName(): String?
    fun getDeaconsSchoolYearName(): String?
}
