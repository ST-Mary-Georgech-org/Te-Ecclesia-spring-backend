package org.teEcclesia.exams.repository.projection

interface AnswerBlankSelectionProjection {
    fun getAnswerId(): Long
    fun getBlankIndex(): Int?
    fun getBlankText(): String?
}
