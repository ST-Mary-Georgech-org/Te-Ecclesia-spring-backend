package org.teEcclesia.exams.repository.projection

import org.teEcclesia.identity.entity.enums.UserStatus
import java.util.UUID

interface DirectGradeImportUserProjection {
    fun getId(): UUID
    fun getCode(): String?
    fun getDisplayName(): String
    fun getDeleted(): Boolean
    fun getStatus(): UserStatus
    fun getDeaconsSchoolLevelId(): Long?
    fun getDeaconsSchoolYearId(): Long?
    fun getDeaconsSchoolYearName(): String?
}
