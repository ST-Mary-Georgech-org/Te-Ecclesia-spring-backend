package org.teEcclesia.exams.engine

import org.teEcclesia.exams.entity.QuestionBankOption

data class GradedSelectionItem(
    val option: QuestionBankOption?,
    val matchedOption: QuestionBankOption?,
    val selectedOrder: Int?,
    val blankIndex: Int?,
    val blankText: String?,
    val isItemCorrect: Boolean?
)
