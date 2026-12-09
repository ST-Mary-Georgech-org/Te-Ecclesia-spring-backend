package org.teEcclesia.exams.repository.projection

interface KhademResponsibleLevelProjection {
    fun getProfileId(): Long
    fun getLevelId(): Long
    fun getLevelName(): String
}
