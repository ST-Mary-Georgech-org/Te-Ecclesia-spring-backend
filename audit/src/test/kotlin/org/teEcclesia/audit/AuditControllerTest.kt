package org.teEcclesia.audit

import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.PageRequest
import org.springframework.http.HttpStatus

class AuditControllerTest {

    private val auditService: AuditService = mockk()
    private val auditController = AuditController(auditService)

    @Test
    fun `getAuditableEntities returns entities`() {
        val entities = listOf(AuditableEntityDto("user", "User"))
        every { auditService.getAuditableEntities() } returns entities

        val response = auditController.getAuditableEntities()

        assertEquals(HttpStatus.OK, response.statusCode)
        assertEquals(entities, response.body)
    }

    @Test
    fun `getAudits returns page of audits`() {
        val pageable = PageRequest.of(0, 10)
        val auditsPage = PageImpl(listOf<AuditDto>())
        every { auditService.getAudits("user", "123", pageable) } returns auditsPage

        val response = auditController.getAudits("user", "123", pageable)

        assertEquals(HttpStatus.OK, response.statusCode)
        assertEquals(auditsPage, response.body)
    }

    @Test
    fun `revertEntity successfully reverts`() {
        every { auditService.revertToRevision("user", "123", 1) } returns Unit

        val response = auditController.revertEntity("user", "123", 1)

        assertEquals(HttpStatus.OK, response.statusCode)
        verify { auditService.revertToRevision("user", "123", 1) }
    }
}
