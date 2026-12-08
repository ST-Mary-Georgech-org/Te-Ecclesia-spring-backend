package org.teEcclesia.exams.repository.projection

interface ExamCountProjection {
    fun getExamId(): Long
    fun getCountValue(): Long
}
