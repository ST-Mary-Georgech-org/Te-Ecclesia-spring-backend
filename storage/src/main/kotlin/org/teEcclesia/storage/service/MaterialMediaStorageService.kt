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
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest
import software.amazon.awssdk.services.s3.model.ObjectCannedACL
import software.amazon.awssdk.services.s3.model.PutObjectRequest
import java.util.Locale

@Service
@EnableConfigurationProperties(StorageProperties::class)
class MaterialMediaStorageService(
    private val teEcclesiaS3Client: S3Client,
    private val storageProperties: StorageProperties
) {

    private val logger = LoggerFactory.getLogger(MaterialMediaStorageService::class.java)

    fun uploadMaterialMedia(
        file: MultipartFile,
        category: MaterialMediaCategory,
        folderName: String,
        fileName: String
    ): StoredMaterialMedia {
        if (file.isEmpty || file.size <= 0L) {
            throw IllegalArgumentException("error.materials.empty_file")
        }
        if (file.size > category.maxBytes) {
            throw IllegalArgumentException("error.materials.file_too_large")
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

        val resolvedExtension = resolveExtension(rawExtension, contentType, category.allowedExtensions)
        val normalizedExtension = if (resolvedExtension == "jpeg") "jpg" else resolvedExtension
        val effectiveMimeType = extensionToMimeType[normalizedExtension]
            ?: throw InvalidImageException(normalizedExtension)

        validateMagicBytes(file, normalizedExtension)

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
            return StoredMaterialMedia(
                relativePath = key,
                fileName = displayName,
                mimeType = effectiveMimeType,
                sizeBytes = file.size
            )
        } catch (e: Exception) {
            logger.error("Failed to upload material media to key={}", key, e)
            throw UnknownErrorException("error.storage.upload_failed", e)
        }
    }

    fun deleteObject(relativePath: String) {
        val cleanKey = toRelativePath(relativePath) ?: return
        if (cleanKey.contains("..") || cleanKey.contains('\\')) {
            logger.warn("Skipping R2 delete for invalid path={}", relativePath)
            return
        }
        try {
            val request = DeleteObjectRequest.builder()
                .bucket(storageProperties.bucket)
                .key(cleanKey)
                .build()
            teEcclesiaS3Client.deleteObject(request)
        } catch (e: Exception) {
            logger.warn("Failed to delete R2 object key={}: {}", cleanKey, e.message)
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

    private fun validateMagicBytes(file: MultipartFile, extension: String) {
        val header = ByteArray(16)
        val bytesRead = file.inputStream.use { it.read(header) }
        if (bytesRead <= 0) {
            throw IllegalArgumentException("error.materials.empty_file")
        }
        val valid = when (extension) {
            "jpg" -> bytesRead >= 3 && header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte() && header[2] == 0xFF.toByte()
            "png" -> bytesRead >= 8 && header[0] == 0x89.toByte() && header[1] == 0x50.toByte() && header[2] == 0x4E.toByte() && header[3] == 0x47.toByte()
            "webp" -> bytesRead >= 12 &&
                header[0] == 0x52.toByte() && header[1] == 0x49.toByte() && header[2] == 0x46.toByte() && header[3] == 0x46.toByte() &&
                header[8] == 0x57.toByte() && header[9] == 0x45.toByte() && header[10] == 0x42.toByte() && header[11] == 0x50.toByte()
            "pdf" -> bytesRead >= 4 && header[0] == 0x25.toByte() && header[1] == 0x50.toByte() && header[2] == 0x44.toByte() && header[3] == 0x46.toByte()
            "docx", "pptx", "xlsx" -> bytesRead >= 4 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte() && header[2] == 0x03.toByte() && header[3] == 0x04.toByte()
            "doc", "ppt", "xls" -> bytesRead >= 8 && header[0] == 0xD0.toByte() && header[1] == 0xCF.toByte() && header[2] == 0x11.toByte() && header[3] == 0xE0.toByte()
            "txt" -> (0 until bytesRead).none { header[it] == 0x00.toByte() }
            "mp3" -> (bytesRead >= 3 && header[0] == 0x49.toByte() && header[1] == 0x44.toByte() && header[2] == 0x33.toByte()) ||
                (bytesRead >= 2 && header[0] == 0xFF.toByte() && (header[1].toInt() and 0xE0) == 0xE0)
            "aac" -> (bytesRead >= 2 && header[0] == 0xFF.toByte() && (header[1].toInt() and 0xF0) == 0xF0) ||
                (bytesRead >= 4 && header[0] == 0x41.toByte() && header[1] == 0x44.toByte() && header[2] == 0x49.toByte() && header[3] == 0x46.toByte())
            "wav" -> bytesRead >= 12 &&
                header[0] == 0x52.toByte() && header[1] == 0x49.toByte() && header[2] == 0x46.toByte() && header[3] == 0x46.toByte() &&
                header[8] == 0x57.toByte() && header[9] == 0x41.toByte() && header[10] == 0x56.toByte() && header[11] == 0x45.toByte()
            "ogg" -> bytesRead >= 4 && header[0] == 0x4F.toByte() && header[1] == 0x67.toByte() && header[2] == 0x67.toByte() && header[3] == 0x53.toByte()
            "m4a", "mp4", "mov" -> bytesRead >= 8 && (
                (header[4] == 0x66.toByte() && header[5] == 0x74.toByte() && header[6] == 0x79.toByte() && header[7] == 0x70.toByte()) ||
                    (header[4] == 0x6D.toByte() && header[5] == 0x6F.toByte() && header[6] == 0x6F.toByte() && header[7] == 0x76.toByte()) ||
                    (header[4] == 0x6D.toByte() && header[5] == 0x64.toByte() && header[6] == 0x61.toByte() && header[7] == 0x74.toByte()) ||
                    (header[4] == 0x77.toByte() && header[5] == 0x69.toByte() && header[6] == 0x64.toByte() && header[7] == 0x65.toByte())
                )
            else -> true
        }
        if (!valid) {
            throw InvalidImageException(extension)
        }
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
            "ppt" to "application/vnd.ms-powerpoint",
            "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "xls" to "application/vnd.ms-excel",
            "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "txt" to "text/plain",
            "m4a" to "audio/mp4",
            "aac" to "audio/aac",
            "mp3" to "audio/mpeg",
            "wav" to "audio/wav",
            "ogg" to "audio/ogg",
            "mp4" to "video/mp4",
            "mov" to "video/quicktime"
        )

        val mimeTypeToExtension = mapOf(
            "image/jpeg" to "jpg",
            "image/jpg" to "jpg",
            "image/png" to "png",
            "image/webp" to "webp",
            "application/pdf" to "pdf",
            "application/msword" to "doc",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document" to "docx",
            "application/vnd.ms-powerpoint" to "ppt",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation" to "pptx",
            "application/vnd.ms-excel" to "xls",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" to "xlsx",
            "text/plain" to "txt",
            "audio/mp4" to "m4a",
            "audio/m4a" to "m4a",
            "audio/x-m4a" to "m4a",
            "audio/aac" to "aac",
            "audio/mpeg" to "mp3",
            "audio/wav" to "wav",
            "audio/x-wav" to "wav",
            "audio/ogg" to "ogg",
            "video/mp4" to "mp4",
            "video/quicktime" to "mov"
        )
    }
}
