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
