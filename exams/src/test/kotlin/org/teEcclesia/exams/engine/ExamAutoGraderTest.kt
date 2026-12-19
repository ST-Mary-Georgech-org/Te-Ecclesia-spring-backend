package org.teEcclesia.exams.engine

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.teEcclesia.exams.api.dto.request.SubmitAnswerRequest
import org.teEcclesia.exams.api.dto.request.SubmitBlankAnswerRequest
import org.teEcclesia.exams.api.dto.request.SubmitMatchedPairRequest
import org.teEcclesia.exams.entity.Exam
import org.teEcclesia.exams.entity.ExamAttempt
import org.teEcclesia.exams.entity.ExamAttemptQuestion
import org.teEcclesia.exams.entity.QuestionBank
import org.teEcclesia.exams.entity.QuestionBankAcceptedAnswer
import org.teEcclesia.exams.entity.QuestionBankOption
import org.teEcclesia.exams.entity.UserTestHelper
import org.teEcclesia.exams.entity.enums.AnswerGradingStatus
import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType
import org.teEcclesia.exams.exception.ExamValidationException
import org.teEcclesia.identity.entity.lookups.DeaconsSchoolLevel
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

class ExamAutoGraderTest {

    private val normalizer = TextNormalizer()
    private val grader = ExamAutoGrader(normalizer)
    private val level = DeaconsSchoolLevel(id = 1L, name = "Level 1")
    private val user = UserTestHelper.adminUser()
    private val now = Instant.now()
    private val exam = Exam(10L, "Exam", null, level, null, emptySet(), BigDecimal("20.00"), false, now.minusSeconds(60), now.plusSeconds(3600), now, user)
    private val attempt = ExamAttempt(UUID.randomUUID(), exam, user, rawBasePointsSum = BigDecimal("10.00"), maxPossibleScore = BigDecimal("20.00"))

    private fun aq(q: QuestionBank, scaled: String = "4.00"): ExamAttemptQuestion {
        return ExamAttemptQuestion(1L, attempt, q, 1, q.basePoints, BigDecimal(scaled), 123L, false)
    }

    private fun q(
        type: QuestionType,
        isAutoGraded: Boolean = true,
        allowPartialCredit: Boolean = false,
        correctBoolean: Boolean? = null,
        text: String = "Question",
        allowedFileTypes: String? = null,
        maxAudioDurationSeconds: Int? = null
    ): QuestionBank {
        return QuestionBank(
            id = 1L,
            level = level,
            questionType = type,
            difficulty = QuestionDifficulty.MEDIUM,
            questionText = text,
            basePoints = BigDecimal("2.00"),
            isAutoGraded = isAutoGraded,
            allowPartialCredit = allowPartialCredit,
            correctBoolean = correctBoolean,
            allowedFileTypes = allowedFileTypes,
            maxAudioDurationSeconds = maxAudioDurationSeconds,
            createdBy = user
        )
    }

    private fun emptyRequest(qId: Long = 1L) = SubmitAnswerRequest(
        questionId = qId,
        answerText = null,
        selectedBoolean = null,
        selectedOptionIds = null,
        matchedPairs = null,
        orderedOptionIds = null,
        blankAnswers = null,
        fileUrl = null,
        fileName = null,
        fileMimeType = null,
        fileSizeBytes = null,
        audioDurationSeconds = null
    )

    @Test
    fun `grades MULTIPLE_CHOICE_SINGLE accurately`() {
        val question = q(QuestionType.MULTIPLE_CHOICE_SINGLE)
        val opt1 = QuestionBankOption(10L, question, "توت", displayOrder = 1, isCorrect = true)
        val opt2 = QuestionBankOption(11L, question, "بابة", displayOrder = 2, isCorrect = false)

        val correctRes = grader.grade(10L, user.id, aq(question), emptyRequest().copy(selectedOptionIds = listOf(10L)), listOf(opt1, opt2), emptyList())
        assertThat(correctRes.isCorrect).isTrue()
        assertThat(correctRes.earnedPoints).isEquivalentAccordingToCompareTo(BigDecimal("4.00"))

        val wrongRes = grader.grade(10L, user.id, aq(question), emptyRequest().copy(selectedOptionIds = listOf(11L)), listOf(opt1, opt2), emptyList())
        assertThat(wrongRes.isCorrect).isFalse()
        assertThat(wrongRes.earnedPoints).isEquivalentAccordingToCompareTo(BigDecimal("0.00"))
    }

    @Test
    fun `grades MULTIPLE_CHOICE_MULTI with partial credit and anti-gaming penalty`() {
        val question = q(QuestionType.MULTIPLE_CHOICE_MULTI, allowPartialCredit = true)
        val opts = listOf(
            QuestionBankOption(1L, question, "A", displayOrder = 1, isCorrect = true),
            QuestionBankOption(2L, question, "B", displayOrder = 2, isCorrect = true),
            QuestionBankOption(3L, question, "C", displayOrder = 3, isCorrect = false),
            QuestionBankOption(4L, question, "D", displayOrder = 4, isCorrect = false)
        )

        val oneOfTwo = grader.grade(10L, user.id, aq(question), emptyRequest().copy(selectedOptionIds = listOf(1L)), opts, emptyList())
        assertThat(oneOfTwo.earnedPoints).isEquivalentAccordingToCompareTo(BigDecimal("2.00"))

        val allFour = grader.grade(10L, user.id, aq(question), emptyRequest().copy(selectedOptionIds = listOf(1L, 2L, 3L, 4L)), opts, emptyList())
        assertThat(allFour.earnedPoints).isEquivalentAccordingToCompareTo(BigDecimal("0.00"))
    }

    @Test
    fun `grades TRUE_FALSE accurately`() {
        val question = q(QuestionType.TRUE_FALSE, correctBoolean = true)
        val res = grader.grade(10L, user.id, aq(question), emptyRequest().copy(selectedBoolean = true), emptyList(), emptyList())
        assertThat(res.isCorrect).isTrue()
        assertThat(res.earnedPoints).isEquivalentAccordingToCompareTo(BigDecimal("4.00"))
    }

    @Test
    fun `grades MATCHING using secure matchKey with partial credit`() {
        val question = q(QuestionType.MATCHING, allowPartialCredit = true)
        val k1 = UUID.randomUUID()
        val k2 = UUID.randomUUID()
        val opts = listOf(
            QuestionBankOption(1L, question, "نيروز", matchText = "1 توت", matchKey = k1, displayOrder = 1),
            QuestionBankOption(2L, question, "صليب", matchText = "17 توت", matchKey = k2, displayOrder = 2)
        )

        val swapped = grader.grade(
            10L,
            user.id,
            aq(question),
            emptyRequest().copy(
                matchedPairs = listOf(
                    SubmitMatchedPairRequest(1L, k2),
                    SubmitMatchedPairRequest(2L, k1)
                )
            ),
            opts,
            emptyList()
        )
        assertThat(swapped.isCorrect).isFalse()
        assertThat(swapped.earnedPoints).isEquivalentAccordingToCompareTo(BigDecimal("0.00"))

        val exact = grader.grade(
            10L,
            user.id,
            aq(question),
            emptyRequest().copy(
                matchedPairs = listOf(
                    SubmitMatchedPairRequest(1L, k1),
                    SubmitMatchedPairRequest(2L, k2)
                )
            ),
            opts,
            emptyList()
        )
        assertThat(exact.isCorrect).isTrue()
        assertThat(exact.earnedPoints).isEquivalentAccordingToCompareTo(BigDecimal("4.00"))
    }

    @Test
    fun `rejects empty options in MATCHING and ORDERING`() {
        val matchingQ = q(QuestionType.MATCHING)
        assertThrows<ExamValidationException> {
            grader.grade(10L, user.id, aq(matchingQ), emptyRequest().copy(matchedPairs = emptyList()), emptyList(), emptyList())
        }

        val orderingQ = q(QuestionType.ORDERING)
        assertThrows<ExamValidationException> {
            grader.grade(10L, user.id, aq(orderingQ), emptyRequest().copy(orderedOptionIds = emptyList()), emptyList(), emptyList())
        }
    }

    @Test
    fun `grades ORDERING accurately`() {
        val question = q(QuestionType.ORDERING, allowPartialCredit = true)
        val opts = listOf(
            QuestionBankOption(1L, question, "Step 1", displayOrder = 1, correctOrder = 1),
            QuestionBankOption(2L, question, "Step 2", displayOrder = 2, correctOrder = 2),
            QuestionBankOption(3L, question, "Step 3", displayOrder = 3, correctOrder = 3),
            QuestionBankOption(4L, question, "Step 4", displayOrder = 4, correctOrder = 4)
        )

        val twoCorrect = grader.grade(10L, user.id, aq(question), emptyRequest().copy(orderedOptionIds = listOf(1L, 2L, 4L, 3L)), opts, emptyList())
        assertThat(twoCorrect.isCorrect).isFalse()
        assertThat(twoCorrect.earnedPoints).isEquivalentAccordingToCompareTo(BigDecimal("2.00"))
    }

    @Test
    fun `grades SHORT_ANSWER using pre-normalized stored text`() {
        val question = q(QuestionType.SHORT_ANSWER, isAutoGraded = true)
        val accepted = listOf(
            QuestionBankAcceptedAnswer(1L, question, 0, "أورشليم", normalizer.normalize("أورشليم", false, true))
        )

        val res = grader.grade(10L, user.id, aq(question), emptyRequest().copy(answerText = "  اورشليم  "), emptyList(), accepted)
        assertThat(res.gradingStatus).isEqualTo(AnswerGradingStatus.AUTO_GRADED)
        assertThat(res.isCorrect).isTrue()
        assertThat(res.earnedPoints).isEquivalentAccordingToCompareTo(BigDecimal("4.00"))
    }

    @Test
    fun `grades FILL_IN_THE_BLANK with partial credit and manual fallback`() {
        val autoQ = q(QuestionType.FILL_IN_THE_BLANK, isAutoGraded = true, allowPartialCredit = true, text = "في {{1}} ثم {{2}}")
        val accepted = listOf(
            QuestionBankAcceptedAnswer(1L, autoQ, 1, "بيت لحم", normalizer.normalize("بيت لحم", false, true)),
            QuestionBankAcceptedAnswer(2L, autoQ, 2, "الناصرة", normalizer.normalize("الناصرة", false, true))
        )
        val res = grader.grade(
            10L,
            user.id,
            aq(autoQ),
            emptyRequest().copy(
                blankAnswers = listOf(
                    SubmitBlankAnswerRequest(1, "بيت لحم"),
                    SubmitBlankAnswerRequest(2, "مصر")
                )
            ),
            emptyList(),
            accepted
        )
        assertThat(res.isCorrect).isFalse()
        assertThat(res.earnedPoints).isEquivalentAccordingToCompareTo(BigDecimal("2.00"))

        val manualQ = q(QuestionType.FILL_IN_THE_BLANK, isAutoGraded = false, text = "في {{1}}")
        val manualRes = grader.grade(
            10L,
            user.id,
            aq(manualQ),
            emptyRequest().copy(blankAnswers = listOf(SubmitBlankAnswerRequest(1, "أي نص"))),
            emptyList(),
            emptyList()
        )
        assertThat(manualRes.gradingStatus).isEqualTo(AnswerGradingStatus.PENDING_MANUAL_REVIEW)
        assertThat(manualRes.earnedPoints).isNull()
    }

    @Test
    fun `rejects media answer pointing outside student submission directory or wrong question prefix`() {
        val question = q(QuestionType.FILE_UPLOAD, isAutoGraded = false)
        assertThrows<ExamValidationException> {
            grader.grade(
                10L,
                user.id,
                aq(question),
                emptyRequest().copy(fileUrl = "exams/999/submissions/other/q-1-hack.pdf"),
                emptyList(),
                emptyList()
            )
        }
        assertThrows<ExamValidationException> {
            grader.grade(
                10L,
                user.id,
                aq(question),
                emptyRequest().copy(fileUrl = "exams/10/submissions/${user.id}/q-999-other.pdf"),
                emptyList(),
                emptyList()
            )
        }
    }

    @Test
    fun `validates allowedFileTypes and fileSizeBytes for FILE_UPLOAD`() {
        val pdfOnlyQ = q(QuestionType.FILE_UPLOAD, isAutoGraded = false, allowedFileTypes = "PDF")
        val validUrl = "exams/10/submissions/${user.id}/q-1-abc.pdf"

        val validRes = grader.grade(
            10L,
            user.id,
            aq(pdfOnlyQ),
            emptyRequest().copy(fileUrl = validUrl, fileSizeBytes = 1024L),
            emptyList(),
            emptyList()
        )
        assertThat(validRes.gradingStatus).isEqualTo(AnswerGradingStatus.PENDING_MANUAL_REVIEW)
        assertThat(validRes.fileUrl).isEqualTo(validUrl)

        val wrongExtEx = assertThrows<ExamValidationException> {
            grader.grade(
                10L,
                user.id,
                aq(pdfOnlyQ),
                emptyRequest().copy(fileUrl = "exams/10/submissions/${user.id}/q-1-abc.jpg", fileSizeBytes = 1024L),
                emptyList(),
                emptyList()
            )
        }
        assertThat(wrongExtEx.message).isEqualTo("error.exam.invalid_file_type")

        assertThrows<ExamValidationException> {
            grader.grade(
                10L,
                user.id,
                aq(pdfOnlyQ),
                emptyRequest().copy(fileUrl = validUrl, fileSizeBytes = 0L),
                emptyList(),
                emptyList()
            )
        }
    }

    @Test
    fun `enforces maxAudioDurationSeconds for AUDIO_RECORDING`() {
        val audioQ = q(QuestionType.AUDIO_RECORDING, isAutoGraded = false, maxAudioDurationSeconds = 60)
        val validUrl = "exams/10/submissions/${user.id}/q-1-rec.m4a"

        val okRes = grader.grade(
            10L,
            user.id,
            aq(audioQ),
            emptyRequest().copy(fileUrl = validUrl, audioDurationSeconds = 60, fileSizeBytes = 2048L),
            emptyList(),
            emptyList()
        )
        assertThat(okRes.audioDurationSeconds).isEqualTo(60)

        val exceededEx = assertThrows<ExamValidationException> {
            grader.grade(
                10L,
                user.id,
                aq(audioQ),
                emptyRequest().copy(fileUrl = validUrl, audioDurationSeconds = 61, fileSizeBytes = 2048L),
                emptyList(),
                emptyList()
            )
        }
        assertThat(exceededEx.message).isEqualTo("error.exam.audio_duration_exceeded")
    }

    @Test
    fun `forcedSubmit scores missing or empty answers as zero AUTO_GRADED across all question types`() {
        val k1 = UUID.randomUUID()
        val matchingQ = q(QuestionType.MATCHING)
        val matchingOpts = listOf(QuestionBankOption(1L, matchingQ, "L", matchText = "R", matchKey = k1, displayOrder = 1))
        val orderingQ = q(QuestionType.ORDERING)
        val orderingOpts = listOf(QuestionBankOption(1L, orderingQ, "S1", displayOrder = 1, correctOrder = 1))
        val mcqSingleQ = q(QuestionType.MULTIPLE_CHOICE_SINGLE)
        val mcqMultiQ = q(QuestionType.MULTIPLE_CHOICE_MULTI)
        val mcqOpts = listOf(QuestionBankOption(1L, mcqSingleQ, "A", displayOrder = 1, isCorrect = true))

        val cases = listOf(
            q(QuestionType.ESSAY, isAutoGraded = false) to emptyList<QuestionBankOption>(),
            q(QuestionType.SHORT_ANSWER, isAutoGraded = true) to emptyList(),
            q(QuestionType.TRUE_FALSE, correctBoolean = true) to emptyList(),
            mcqSingleQ to mcqOpts,
            mcqMultiQ to mcqOpts,
            matchingQ to matchingOpts,
            orderingQ to orderingOpts,
            q(QuestionType.FILL_IN_THE_BLANK, text = "In {{1}}") to emptyList(),
            q(QuestionType.FILE_UPLOAD, isAutoGraded = false) to emptyList(),
            q(QuestionType.AUDIO_RECORDING, isAutoGraded = false) to emptyList()
        )

        cases.forEach { (question, opts) ->
            val result = grader.grade(
                examId = 10L,
                studentId = user.id,
                attemptQuestion = aq(question),
                request = emptyRequest(question.id),
                options = opts,
                acceptedAnswers = emptyList(),
                forcedSubmit = true
            )
            if (question.isAutoGraded) {
                assertThat(result.gradingStatus).isEqualTo(AnswerGradingStatus.AUTO_GRADED)
                assertThat(result.isCorrect).isFalse()
                assertThat(result.earnedPoints).isEquivalentAccordingToCompareTo(BigDecimal.ZERO)
            } else {
                assertThat(result.gradingStatus).isEqualTo(AnswerGradingStatus.PENDING_MANUAL_REVIEW)
                assertThat(result.isCorrect).isNull()
                assertThat(result.earnedPoints).isNull()
            }
            assertThat(result.selections).isEmpty()
        }
    }

    @Test
    fun `ExamAllowedFileTypes validates presets and custom subsets`() {
        assertThat(ExamAllowedFileTypes.validateAndNormalize(null)).isEqualTo("ANY")
        assertThat(ExamAllowedFileTypes.validateAndNormalize(" image ")).isEqualTo("IMAGE")
        assertThat(ExamAllowedFileTypes.validateAndNormalize("pdf")).isEqualTo("PDF")
        assertThat(ExamAllowedFileTypes.validateAndNormalize("document")).isEqualTo("DOCUMENT")
        assertThat(ExamAllowedFileTypes.validateAndNormalize(" .JPG , pdf , jpg ")).isEqualTo("jpg,pdf")

        assertThat(ExamAllowedFileTypes.resolveAllowedExtensions("IMAGE")).containsExactly("jpg", "jpeg", "png", "webp")
        assertThat(ExamAllowedFileTypes.resolveAllowedExtensions("PDF")).containsExactly("pdf")
        assertThat(ExamAllowedFileTypes.resolveAllowedExtensions("DOCUMENT")).containsExactly("pdf", "doc", "docx")
        assertThat(ExamAllowedFileTypes.resolveAllowedExtensions("jpg,pdf")).containsExactly("jpg", "jpeg", "pdf")

        assertThrows<ExamValidationException> {
            ExamAllowedFileTypes.validateAndNormalize("exe")
        }
        assertThrows<ExamValidationException> {
            ExamAllowedFileTypes.resolveAllowedExtensions("pdf,html")
        }
    }
}
