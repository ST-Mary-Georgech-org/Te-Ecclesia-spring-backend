package org.teEcclesia.exams.repository.projection

interface ExamQuestionCountProjection {
    fun getExamId(): Long
    fun getQuestionCount(): Long
}
