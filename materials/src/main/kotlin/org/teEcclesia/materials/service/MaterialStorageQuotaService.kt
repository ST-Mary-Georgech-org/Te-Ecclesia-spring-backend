package org.teEcclesia.materials.service

import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.data.domain.Pageable
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.teEcclesia.materials.api.dto.response.LargestAttachmentResponse
import org.teEcclesia.materials.api.dto.response.StorageUsageResponse
import org.teEcclesia.materials.exception.MaterialStorageQuotaExceededException
import org.teEcclesia.materials.repository.MaterialAttachmentRepository
import kotlin.math.round

@Service
@EnableConfigurationProperties(MaterialStorageProperties::class)
class MaterialStorageQuotaService(
    private val materialAttachmentRepository: MaterialAttachmentRepository,
    private val storageProperties: MaterialStorageProperties
) {

    @Transactional(readOnly = true)
    fun assertCanUpload(incomingBytes: Long) {
        val currentUsed = materialAttachmentRepository.sumAllFileSizeBytes()
        if (currentUsed + incomingBytes > storageProperties.maxBytes) {
            throw MaterialStorageQuotaExceededException()
        }
    }

    @Transactional(readOnly = true)
    fun getStorageUsage(pageable: Pageable): StorageUsageResponse {
        val usedBytes = materialAttachmentRepository.sumAllFileSizeBytes()
        val maxBytes = storageProperties.maxBytes.coerceAtLeast(1L)
        val rawPercent = (usedBytes.toDouble() / maxBytes.toDouble()) * 100.0
        val usagePercent = round(rawPercent * 100.0) / 100.0
        val warningReached = usagePercent >= storageProperties.warningThresholdPercent.toDouble()
        val quotaExceeded = usedBytes >= storageProperties.maxBytes

        val largestPage = materialAttachmentRepository.findLargestAttachmentsPage(pageable).map { row ->
            LargestAttachmentResponse(
                attachmentId = row.getAttachmentId(),
                materialId = row.getMaterialId(),
                materialTitle = row.getMaterialTitle(),
                levelId = row.getLevelId(),
                levelName = row.getLevelName(),
                attachmentTitle = row.getAttachmentTitle(),
                attachmentType = row.getAttachmentType(),
                originalFileName = row.getOriginalFileName(),
                fileSizeBytes = row.getFileSizeBytes(),
                createdAt = row.getCreatedAt()
            )
        }

        return StorageUsageResponse(
            usedBytes = usedBytes,
            maxBytes = storageProperties.maxBytes,
            usagePercent = usagePercent,
            warningThresholdPercent = storageProperties.warningThresholdPercent,
            warningReached = warningReached,
            quotaExceeded = quotaExceeded,
            largestAttachments = largestPage
        )
    }
}
