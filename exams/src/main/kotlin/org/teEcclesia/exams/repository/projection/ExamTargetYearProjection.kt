package org.teEcclesia.exams.repository.projection

interface ExamTargetYearProjection {
    fun getExamId(): Long
    fun getYearId(): Long
}
