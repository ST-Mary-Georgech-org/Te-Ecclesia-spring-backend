package org.teEcclesia.audit

import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.*

@RestController
@RequestMapping("/api/v1/audit")
class AuditController(
    private val auditService: AuditService
) {

    @GetMapping("/entities")
    @PreAuthorize("hasRole('ADMIN')")
    fun getAuditableEntities(): ResponseEntity<List<AuditableEntityDto>> {
        return ResponseEntity.ok(auditService.getAuditableEntities())
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    fun getAudits(
        @RequestParam entityType: String,
        @RequestParam(required = false) entityId: String?,
        pageable: Pageable
    ): ResponseEntity<Page<AuditDto>> {
        val audits = auditService.getAudits(entityType, entityId, pageable)
        return ResponseEntity.ok(audits)
    }

    @PostMapping("/revert")
    @PreAuthorize("hasRole('ADMIN')")
    fun revertEntity(
        @RequestParam entityType: String,
        @RequestParam entityId: String,
        @RequestParam revisionId: Int
    ): ResponseEntity<String> {
        auditService.revertToRevision(entityType, entityId, revisionId)
        return ResponseEntity.ok("Entity reverted successfully")
    }
}
