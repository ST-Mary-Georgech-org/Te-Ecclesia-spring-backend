package org.teEcclesia.exams.engine

import org.teEcclesia.exams.exception.ExamValidationException
import org.teEcclesia.storage.service.ExamMediaCategory
import java.util.Locale

object ExamAllowedFileTypes {

    private val presetExtensions: Map<String, Set<String>> = mapOf(
        "ANY" to ExamMediaCategory.STUDENT_FILE.allowedExtensions,
        "IMAGE" to setOf("jpg", "jpeg", "png", "webp"),
        "PDF" to setOf("pdf"),
        "DOCUMENT" to setOf("pdf", "doc", "docx")
    )

    fun validateAndNormalize(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) {
            return "ANY"
        }
        val upper = trimmed.uppercase(Locale.ROOT)
        if (upper in presetExtensions) {
            return upper
        }
        val tokens = parseCustomTokens(trimmed)
        return tokens.distinct().joinToString(",")
    }

    fun resolveAllowedExtensions(allowedFileTypes: String?): Set<String> {
        val trimmed = allowedFileTypes?.trim().orEmpty()
        if (trimmed.isEmpty()) {
            return ExamMediaCategory.STUDENT_FILE.allowedExtensions
        }
        val upper = trimmed.uppercase(Locale.ROOT)
        presetExtensions[upper]?.let { return it }

        val tokens = parseCustomTokens(trimmed)
        val resolved = tokens.toMutableSet()
        if ("jpg" in resolved) {
            resolved.add("jpeg")
        }
        if ("jpeg" in resolved) {
            resolved.add("jpg")
        }
        return resolved
    }

    private fun parseCustomTokens(raw: String): List<String> {
        val parts = raw.split(',').map { it.trim().removePrefix(".").lowercase(Locale.ROOT) }
        if (parts.isEmpty() || parts.any { it.isEmpty() || it !in ExamMediaCategory.STUDENT_FILE.allowedExtensions }) {
            throw ExamValidationException("error.exam.invalid_file_type")
        }
        return parts
    }
}
