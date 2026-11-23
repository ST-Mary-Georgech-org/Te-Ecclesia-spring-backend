package org.teEcclesia.storage.service

data class StoredExamMedia(
    val relativePath: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long
)
