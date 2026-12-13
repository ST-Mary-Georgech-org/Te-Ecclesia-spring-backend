package org.teEcclesia.materials.repository.projection

interface MaterialTargetYearProjection {
    fun getMaterialId(): Long
    fun getYearId(): Long
    fun getYearName(): String
}
