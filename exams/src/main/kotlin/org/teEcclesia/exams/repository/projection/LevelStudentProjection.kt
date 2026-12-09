package org.teEcclesia.exams.repository.projection

import java.util.UUID

interface LevelStudentProjection {
    fun getStudentId(): UUID
    fun getStudentName(): String
    fun getStudentCode(): String?
    fun getDeaconsYearName(): String?
}
