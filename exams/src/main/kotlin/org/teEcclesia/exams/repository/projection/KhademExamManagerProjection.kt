package org.teEcclesia.exams.repository.projection

import java.util.UUID

interface KhademExamManagerProjection {
    fun getProfileId(): Long
    fun getUserId(): UUID
    fun getCode(): String?
    fun getDisplayName(): String
    fun getFirstName(): String
    fun getSecondName(): String
    fun getThirdName(): String
    fun getLastName(): String
    fun getPhone(): String
    fun getEmail(): String?
    fun getImageUrl(): String?
    fun getCanManageExams(): Boolean
    fun getCanManageMaterials(): Boolean
    fun getCanManageAllExamLevels(): Boolean
}
