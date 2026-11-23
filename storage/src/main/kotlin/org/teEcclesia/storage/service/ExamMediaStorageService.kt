package org.teEcclesia.storage.service

import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.stereotype.Service
import org.springframework.web.multipart.MultipartFile
import org.teEcclesia.storage.config.StorageProperties
import org.teEcclesia.storage.exception.InvalidImageException
import org.teEcclesia.storage.exception.UnknownErrorException
import software.amazon.awssdk.core.sync.RequestBody
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.model.ObjectCannedACL
import software.amazon.awssdk.services.s3.model.PutObjectRequest

@Service
@EnableConfigurationProperties(StorageProperties::class)
class ExamMediaStorageService(
    private val teEcclesiaS3Client: S3Client,
    private val storageProperties: StorageProperties
) {

    fun uploadExamMedia(
        file: MultipartFile,
        category: ExamMediaCategory,
        folderName: String,
        fileName: String
    ): StoredExamMedia {
        if (file.isEmpty || file.size <= 0L) {
            throw IllegalArgumentException("error.exam.empty_file")
        }
        if (file.size > category.maxBytes) {
            throw IllegalArgumentException("error.exam.file_too_large")
        }

        val rawExtension = file.originalFilename
            ?.substringAfterLast('.', "")
            ?.lowercase()
            ?.takeIf { it.isNotBlank() }

        val contentType = file.contentType?.lowercase()?.substringBefore(';')?.trim()
        val resolvedExtension = resolveExtension(rawExtension, contentType, category)
        val normalizedExtension = if (resolvedExtension == "jpeg") "jpg" else resolvedExtension
        val effectiveMimeType = extensionToMimeType[normalizedExtension]
            ?: throw InvalidImageException("error.storage.invalid_extension")

        val cleanFolder = folderName.trim('/')
        val key = "$cleanFolder/$fileName.$normalizedExtension"

        try {
            val request = PutObjectRequest.builder()
                .bucket(storageProperties.bucket)
                .key(key)
                .contentType(effectiveMimeType)
                .acl(ObjectCannedACL.PUBLIC_READ)
                .build()
            teEcclesiaS3Client.putObject(request, RequestBody.fromBytes(file.bytes))
            val displayName = file.originalFilename?.takeIf { it.isNotBlank() } ?: "$fileName.$normalizedExtension"
            return StoredExamMedia(
                relativePath = key,
                fileName = displayName,
                mimeType = effectiveMimeType,
                sizeBytes = file.size
            )
        } catch (e: Exception) {
            throw UnknownErrorException(e.message ?: "error.storage.upload_failed", e)
        }
    }

    fun toPublicUrl(relativePath: String?): String? {
        val trimmed = relativePath?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed
        }
        val base = storageProperties.cdnEndpoint.trimEnd('/')
        return "$base/${trimmed.trimStart('/')}"
    }

    fun toRelativePath(pathOrUrl: String?): String? {
        val trimmed = pathOrUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val base = storageProperties.cdnEndpoint.trimEnd('/')
        return if (base.isNotEmpty() && trimmed.startsWith("$base/")) {
            trimmed.removePrefix("$base/")
        } else {
            trimmed.trimStart('/')
        }
    }

    private fun resolveExtension(
        rawExtension: String?,
        contentType: String?,
        category: ExamMediaCategory
    ): String {
        if (rawExtension != null) {
            if (rawExtension !in category.allowedExtensions) {
                throw InvalidImageException("error.storage.invalid_extension")
            }
            return rawExtension
        }
        val fromMime = contentType?.let { mimeTypeToExtension[it] }
        if (fromMime != null && fromMime in category.allowedExtensions) {
            return fromMime
        }
        throw InvalidImageException("error.storage.invalid_extension")
    }

    private companion object {
        val extensionToMimeType = mapOf(
            "jpg" to "image/jpeg",
            "png" to "image/png",
            "webp" to "image/webp",
            "pdf" to "application/pdf",
            "doc" to "application/msword",
            "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "m4a" to "audio/mp4",
            "aac" to "audio/aac",
            "mp3" to "audio/mpeg",
            "wav" to "audio/wav",
            "ogg" to "audio/ogg"
        )

        val mimeTypeToExtension = mapOf(
            "image/jpeg" to "jpg",
            "image/jpg" to "jpg",
            "image/png" to "png",
            "image/webp" to "webp",
            "application/pdf" to "pdf",
            "application/msword" to "doc",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document" to "docx",
            "audio/mp4" to "m4a",
            "audio/m4a" to "m4a",
            "audio/x-m4a" to "m4a",
            "audio/aac" to "aac",
            "audio/mpeg" to "mp3",
            "audio/wav" to "wav",
            "audio/x-wav" to "wav",
            "audio/ogg" to "ogg"
        )
    }
}
