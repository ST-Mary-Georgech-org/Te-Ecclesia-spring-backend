package org.teEcclesia.storage.service

import org.slf4j.LoggerFactory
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
import java.util.Locale

@Service
@EnableConfigurationProperties(StorageProperties::class)
class ExamMediaStorageService(
    private val teEcclesiaS3Client: S3Client,
    private val storageProperties: StorageProperties
) {

    private val logger = LoggerFactory.getLogger(ExamMediaStorageService::class.java)

    fun uploadExamMedia(
        file: MultipartFile,
        category: ExamMediaCategory,
        folderName: String,
        fileName: String,
        allowedExtensionsOverride: Set<String>? = null
    ): StoredExamMedia {
        if (file.isEmpty || file.size <= 0L) {
            throw IllegalArgumentException("error.exam.empty_file")
        }
        if (file.size > category.maxBytes) {
            throw IllegalArgumentException("error.exam.file_too_large")
        }

        val cleanFileName = fileName.trim()
        if (cleanFileName.isEmpty() || cleanFileName.contains("..") || cleanFileName.contains('/') || cleanFileName.contains('\\')) {
            throw IllegalArgumentException("error.storage.invalid_path")
        }

        val cleanFolder = folderName.trim().trim('/')
        if (cleanFolder.contains("..") || cleanFolder.contains('\\')) {
            throw IllegalArgumentException("error.storage.invalid_path")
        }

        val rawExtension = file.originalFilename
            ?.substringAfterLast('.', "")
            ?.lowercase(Locale.ROOT)
            ?.takeIf { it.isNotBlank() }

        val contentType = file.contentType
            ?.lowercase(Locale.ROOT)
            ?.substringBefore(';')
            ?.trim()
            ?.takeIf { it.isNotBlank() }

        val effectiveAllowed = resolveEffectiveAllowedExtensions(category, allowedExtensionsOverride)
        val resolvedExtension = resolveExtension(rawExtension, contentType, effectiveAllowed)
        val normalizedExtension = if (resolvedExtension == "jpeg") "jpg" else resolvedExtension
        val effectiveMimeType = extensionToMimeType[normalizedExtension]
            ?: throw InvalidImageException(normalizedExtension)

        val key = if (cleanFolder.isEmpty()) {
            "$cleanFileName.$normalizedExtension"
        } else {
            "$cleanFolder/$cleanFileName.$normalizedExtension"
        }

        try {
            val request = PutObjectRequest.builder()
                .bucket(storageProperties.bucket)
                .key(key)
                .contentType(effectiveMimeType)
                .acl(ObjectCannedACL.PUBLIC_READ)
                .build()
            file.inputStream.use { inputStream ->
                teEcclesiaS3Client.putObject(request, RequestBody.fromInputStream(inputStream, file.size))
            }
            val displayName = file.originalFilename?.takeIf { it.isNotBlank() } ?: "$cleanFileName.$normalizedExtension"
            return StoredExamMedia(
                relativePath = key,
                fileName = displayName,
                mimeType = effectiveMimeType,
                sizeBytes = file.size
            )
        } catch (e: Exception) {
            logger.error("Failed to upload exam media to key={}", key, e)
            throw UnknownErrorException("error.storage.upload_failed", e)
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

    private fun resolveEffectiveAllowedExtensions(
        category: ExamMediaCategory,
        allowedExtensionsOverride: Set<String>?
    ): Set<String> {
        if (allowedExtensionsOverride == null) {
            return category.allowedExtensions
        }
        val normalizedOverride = allowedExtensionsOverride
            .map { it.trim().removePrefix(".").lowercase(Locale.ROOT) }
            .toSet()
        return category.allowedExtensions.filterTo(mutableSetOf()) { ext ->
            ext in normalizedOverride ||
                (ext == "jpeg" && "jpg" in normalizedOverride) ||
                (ext == "jpg" && "jpeg" in normalizedOverride)
        }
    }

    private fun resolveExtension(
        rawExtension: String?,
        contentType: String?,
        effectiveAllowed: Set<String>
    ): String {
        if (rawExtension != null) {
            if (rawExtension !in effectiveAllowed) {
                throw InvalidImageException(rawExtension)
            }
            val normalizedFromName = if (rawExtension == "jpeg") "jpg" else rawExtension
            if (contentType != null && contentType != OCTET_STREAM) {
                val extensionFromMime = mimeTypeToExtension[contentType]
                    ?: throw InvalidImageException(contentType)
                if (extensionFromMime != normalizedFromName) {
                    throw InvalidImageException(contentType)
                }
            }
            return rawExtension
        }
        val fromMime = contentType?.let { mimeTypeToExtension[it] }
        if (fromMime != null && fromMime in effectiveAllowed) {
            return fromMime
        }
        throw InvalidImageException(contentType ?: "unknown")
    }

    private companion object {
        const val OCTET_STREAM = "application/octet-stream"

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
