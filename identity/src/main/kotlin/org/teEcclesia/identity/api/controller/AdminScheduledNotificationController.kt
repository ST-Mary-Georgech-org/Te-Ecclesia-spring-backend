package org.teEcclesia.identity.api.controller

import jakarta.validation.Valid
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.web.PageableDefault
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.teEcclesia.identity.api.dto.request.ScheduledNotificationRequest
import org.teEcclesia.identity.api.dto.request.ToggleScheduledNotificationRequest
import org.teEcclesia.identity.api.dto.response.ScheduledNotificationDetailResponse
import org.teEcclesia.identity.api.dto.response.ScheduledNotificationSummaryResponse
import org.teEcclesia.identity.service.ScheduledNotificationService
import java.util.UUID

@RestController
@RequestMapping("/api/v1/admin/notifications/scheduled")
@PreAuthorize("hasRole('ADMIN')")
class AdminScheduledNotificationController(
    private val scheduledNotificationService: ScheduledNotificationService
) {

    @GetMapping
    fun list(
        @PageableDefault(size = 20) pageable: Pageable
    ): ResponseEntity<Page<ScheduledNotificationSummaryResponse>> {
        return ResponseEntity.ok(scheduledNotificationService.list(pageable))
    }

    @GetMapping("/{id}")
    fun getById(
        @PathVariable id: Long
    ): ResponseEntity<ScheduledNotificationDetailResponse> {
        return ResponseEntity.ok(scheduledNotificationService.getById(id))
    }

    @PostMapping
    fun create(
        @AuthenticationPrincipal adminId: UUID,
        @Valid @RequestBody request: ScheduledNotificationRequest
    ): ResponseEntity<ScheduledNotificationDetailResponse> {
        return ResponseEntity.ok(scheduledNotificationService.create(adminId, request))
    }

    @PutMapping("/{id}")
    fun update(
        @PathVariable id: Long,
        @Valid @RequestBody request: ScheduledNotificationRequest
    ): ResponseEntity<ScheduledNotificationDetailResponse> {
        return ResponseEntity.ok(scheduledNotificationService.update(id, request))
    }

    @PatchMapping("/{id}/status")
    fun toggleActive(
        @PathVariable id: Long,
        @RequestBody request: ToggleScheduledNotificationRequest
    ): ResponseEntity<ScheduledNotificationSummaryResponse> {
        return ResponseEntity.ok(scheduledNotificationService.toggleActive(id, request.active))
    }

    @DeleteMapping("/{id}")
    fun delete(
        @PathVariable id: Long
    ): ResponseEntity<Unit> {
        scheduledNotificationService.delete(id)
        return ResponseEntity.noContent().build()
    }
}
