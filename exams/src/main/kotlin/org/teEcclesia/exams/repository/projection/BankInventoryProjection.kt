package org.teEcclesia.exams.repository.projection

import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType

interface BankInventoryProjection {
    fun getTopicId(): Long?
    fun getLessonId(): Long?
    fun getQuestionType(): QuestionType
    fun getDifficulty(): QuestionDifficulty
    fun getQuestionCount(): Long
}
