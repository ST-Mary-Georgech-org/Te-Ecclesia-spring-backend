package org.teEcclesia.storage.service

enum class MaterialMediaCategory(
    val maxBytes: Long,
    val allowedExtensions: Set<String>
) {
    IMAGE(
        maxBytes = 5L * 1024L * 1024L,
        allowedExtensions = setOf("jpg", "jpeg", "png", "webp")
    ),
    AUDIO(
        maxBytes = 15L * 1024L * 1024L,
        allowedExtensions = setOf("m4a", "aac", "mp3", "wav", "ogg")
    ),
    PDF(
        maxBytes = 15L * 1024L * 1024L,
        allowedExtensions = setOf("pdf")
    ),
    DOCUMENT(
        maxBytes = 10L * 1024L * 1024L,
        allowedExtensions = setOf("doc", "docx", "ppt", "pptx", "xls", "xlsx", "txt")
    ),
    VIDEO(
        maxBytes = 20L * 1024L * 1024L,
        allowedExtensions = setOf("mp4", "mov")
    )
}
