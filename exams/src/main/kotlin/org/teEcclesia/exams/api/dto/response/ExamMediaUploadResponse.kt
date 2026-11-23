package org.teEcclesia.exams.api.dto.response

data class ExamMediaUploadResponse(
    val relativePath: String,
    val publicUrl: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long
)
