package org.teEcclesia.materials.service

import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Test
import org.springframework.data.domain.Page
import org.springframework.data.domain.PageRequest
import org.teEcclesia.materials.repository.MaterialAttachmentRepository

class MaterialStorageQuotaServiceTest {

    private val materialAttachmentRepository = mockk<MaterialAttachmentRepository>()
    private val properties = MaterialStorageProperties(
        maxBytes = 1000L,
        warningThresholdPercent = 80
    )
    private val quotaService = MaterialStorageQuotaService(
        materialAttachmentRepository = materialAttachmentRepository,
        storageProperties = properties
    )

    @Test
    fun `getStorageUsage flags warningReached at 80 percent`() {
        every { materialAttachmentRepository.sumAllFileSizeBytes() } returns 850L
        every { materialAttachmentRepository.findLargestAttachmentsPage(any()) } returns Page.empty()

        val usage = quotaService.getStorageUsage(PageRequest.of(0, 20))

        assertThat(usage.usedBytes).isEqualTo(850L)
        assertThat(usage.usagePercent).isEqualTo(85.0)
        assertThat(usage.warningReached).isTrue()
        assertThat(usage.quotaExceeded).isFalse()
    }
}
