package org.teEcclesia.storage.service

enum class ExamMediaCategory(
    val maxBytes: Long,
    val allowedExtensions: Set<String>
) {
    QUESTION_IMAGE(
        maxBytes = 5L * 1024L * 1024L,
        allowedExtensions = setOf("jpg", "jpeg", "png", "webp")
    ),
    STUDENT_FILE(
        maxBytes = 10L * 1024L * 1024L,
        allowedExtensions = setOf("jpg", "jpeg", "png", "webp", "pdf", "doc", "docx")
    ),
    STUDENT_AUDIO(
        maxBytes = 10L * 1024L * 1024L,
        allowedExtensions = setOf("m4a", "aac", "mp3", "wav", "ogg")
    )
}
