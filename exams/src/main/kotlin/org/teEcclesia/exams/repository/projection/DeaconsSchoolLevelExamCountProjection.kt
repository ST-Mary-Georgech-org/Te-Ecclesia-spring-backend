package org.teEcclesia.exams.repository.projection

interface DeaconsSchoolLevelExamCountProjection {
    fun getId(): Long
    fun getName(): String
    fun getExamCount(): Long
}

