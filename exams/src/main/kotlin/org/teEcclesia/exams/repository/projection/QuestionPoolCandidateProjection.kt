package org.teEcclesia.exams.repository.projection

import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType
import java.math.BigDecimal

interface QuestionPoolCandidateProjection {
    fun getId(): Long
    fun getLevelId(): Long
    fun getTopicId(): Long?
    fun getLessonId(): Long?
    fun getQuestionType(): QuestionType
    fun getDifficulty(): QuestionDifficulty
    fun getBasePoints(): BigDecimal
    fun getRootQuestionId(): Long?
    fun getIsActive(): Boolean
}
