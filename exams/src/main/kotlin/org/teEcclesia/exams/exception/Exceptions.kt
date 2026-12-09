package org.teEcclesia.exams.exception

import org.teEcclesia.identity.exception.ConflictException
import org.teEcclesia.identity.exception.ResourceNotFoundException
import org.teEcclesia.identity.exception.UnauthorizedException

class ExamNotFoundException(
    message: String = "error.exam.not_found"
) : ResourceNotFoundException(message)

class ExamNotEligibleException(
    message: String = "error.exam.not_eligible"
) : UnauthorizedException(message)

class ExamBlockedException(
    message: String = "error.exam.blocked"
) : UnauthorizedException(message)

class ExamAlreadySubmittedException(
    message: String = "error.exam.already_submitted"
) : ConflictException(message)

class ExamNotStartedException(
    message: String = "error.exam.not_started"
) : RuntimeException(message)

class ExamEndedException(
    message: String = "error.exam.ended"
) : RuntimeException(message)

class ExamValidationException(
    message: String
) : RuntimeException(message)

class QuestionTopicNotFoundException(
    message: String = "error.exam.topic_not_found"
) : ResourceNotFoundException(message)

class QuestionTopicAlreadyExistsException(
    message: String = "error.exam.topic_already_exists"
) : ConflictException(message)

class QuestionTopicLessonNotFoundException(
    message: String = "error.exam.lesson_not_found"
) : ResourceNotFoundException(message)

class QuestionTopicLessonAlreadyExistsException(
    message: String = "error.exam.lesson_already_exists"
) : ConflictException(message)

class BankQuestionNotFoundException(
    message: String = "error.exam.question_not_found"
) : ResourceNotFoundException(message)

class ExamAttemptNotFoundException(
    message: String = "error.exam.attempt_not_found"
) : ResourceNotFoundException(message)

class ExamAnswerNotFoundException(
    message: String = "error.exam.answer_not_found"
) : ResourceNotFoundException(message)

class ExamNoEligibleQuestionsForKidsException(
    message: String = "error.exam.no_eligible_questions_for_kids"
) : RuntimeException(message)

class QuestionTopicInUseException(
    message: String = "error.exam.topic_in_use"
) : ConflictException(message)

class QuestionTopicLessonInUseException(
    message: String = "error.exam.lesson_in_use"
) : ConflictException(message)

class DirectGradeConflictException(
    message: String
) : ConflictException(message)
