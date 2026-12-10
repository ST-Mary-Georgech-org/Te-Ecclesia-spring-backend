package org.teEcclesia.exams.engine

import org.springframework.stereotype.Component
import org.teEcclesia.exams.api.dto.response.TakeExamMatchingRightItemResponse
import org.teEcclesia.exams.api.dto.response.TakeExamOptionResponse
import org.teEcclesia.exams.api.dto.response.TakeExamQuestionResponse
import org.teEcclesia.exams.entity.ExamAttemptQuestion
import org.teEcclesia.exams.entity.QuestionBank
import org.teEcclesia.exams.entity.QuestionBankOption
import org.teEcclesia.exams.entity.enums.QuestionType
import org.teEcclesia.exams.exception.BankQuestionNotFoundException
import org.teEcclesia.exams.repository.QuestionBankOptionRepository
import org.teEcclesia.storage.service.ExamMediaStorageService
import java.math.BigDecimal
import kotlin.random.Random

@Component
class ExamQuestionResponseMapper(
    private val questionBankOptionRepository: QuestionBankOptionRepository,
    private val examMediaStorageService: ExamMediaStorageService,
    private val textNormalizer: TextNormalizer
) {

    fun mapFromSampled(
        sampledQuestions: List<SampledAttemptQuestion>,
        questionsById: Map<Long, QuestionBank>,
        showQuestionPoints: Boolean
    ): List<TakeExamQuestionResponse> {
        if (sampledQuestions.isEmpty()) return emptyList()
        val optionsByQuestionId = loadOptionsByQuestionId(sampledQuestions.map { it.questionId })
        return sampledQuestions.map { item ->
            val question = questionsById[item.questionId] ?: throw BankQuestionNotFoundException()
            buildQuestionResponse(
                question = question,
                questionOrder = item.questionOrder,
                scaledPoints = if (showQuestionPoints) item.scaledPoints else null,
                optionsSeed = item.optionsSeed,
                qOptions = optionsByQuestionId[item.questionId].orEmpty()
            )
        }
    }

    fun mapFromAttemptQuestions(
        attemptQuestions: List<ExamAttemptQuestion>,
        showQuestionPoints: Boolean
    ): List<TakeExamQuestionResponse> {
        if (attemptQuestions.isEmpty()) return emptyList()
        val optionsByQuestionId = loadOptionsByQuestionId(attemptQuestions.map { it.question.id })
        return attemptQuestions.map { aq ->
            buildQuestionResponse(
                question = aq.question,
                questionOrder = aq.questionOrder,
                scaledPoints = if (showQuestionPoints) aq.scaledPoints else null,
                optionsSeed = aq.optionsSeed,
                qOptions = optionsByQuestionId[aq.question.id].orEmpty()
            )
        }
    }

    private fun loadOptionsByQuestionId(questionIds: List<Long>): Map<Long, List<QuestionBankOption>> {
        val distinctIds = questionIds.distinct()
        if (distinctIds.isEmpty()) return emptyMap()
        return questionBankOptionRepository.findByQuestionIdInOrderByQuestionIdAscDisplayOrderAsc(distinctIds)
            .groupBy { it.question.id }
    }

    private fun buildQuestionResponse(
        question: QuestionBank,
        questionOrder: Int,
        scaledPoints: BigDecimal?,
        optionsSeed: Long,
        qOptions: List<QuestionBankOption>
    ): TakeExamQuestionResponse {
        val seedRandom = Random(optionsSeed)

        val options = when (question.questionType) {
            QuestionType.MULTIPLE_CHOICE_SINGLE,
            QuestionType.MULTIPLE_CHOICE_MULTI -> {
                val ordered = if (question.shuffleOptions) qOptions.shuffled(seedRandom) else qOptions
                ordered.map { opt ->
                    TakeExamOptionResponse(
                        id = opt.id,
                        optionText = opt.optionText,
                        imageUrl = examMediaStorageService.toPublicUrl(opt.imageUrl)
                    )
                }
            }
            QuestionType.ORDERING -> {
                qOptions.shuffled(seedRandom).map { opt ->
                    TakeExamOptionResponse(
                        id = opt.id,
                        optionText = opt.optionText,
                        imageUrl = examMediaStorageService.toPublicUrl(opt.imageUrl)
                    )
                }
            }
            else -> emptyList()
        }

        val matchingLeft = if (question.questionType == QuestionType.MATCHING) {
            qOptions.map { opt ->
                TakeExamOptionResponse(
                    id = opt.id,
                    optionText = opt.optionText,
                    imageUrl = examMediaStorageService.toPublicUrl(opt.imageUrl)
                )
            }
        } else {
            emptyList()
        }

        val matchingRight = if (question.questionType == QuestionType.MATCHING) {
            qOptions.mapNotNull { opt ->
                val key = opt.matchKey
                val text = opt.matchText
                if (key != null && text != null) {
                    TakeExamMatchingRightItemResponse(matchKey = key, text = text)
                } else {
                    null
                }
            }.shuffled(seedRandom)
        } else {
            emptyList()
        }

        val blankCount = if (question.questionType == QuestionType.FILL_IN_THE_BLANK) {
            textNormalizer.extractBlankIndices(question.questionText).size
        } else {
            0
        }

        return TakeExamQuestionResponse(
            id = question.id,
            questionType = question.questionType,
            questionText = question.questionText,
            questionOrder = questionOrder,
            scaledPoints = scaledPoints,
            hint = question.hint,
            imageUrl = examMediaStorageService.toPublicUrl(question.imageUrl),
            options = options,
            matchingLeftItems = matchingLeft,
            matchingRightItems = matchingRight,
            blankCount = blankCount,
            allowedFileTypes = question.allowedFileTypes,
            maxAudioDurationSeconds = question.maxAudioDurationSeconds
        )
    }
}
