package org.teEcclesia.storage.service

data class StoredMaterialMedia(
    val relativePath: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long
)
