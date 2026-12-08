package org.teEcclesia.identity.api.controller

import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.*
import org.teEcclesia.identity.api.dto.request.*
import org.teEcclesia.identity.api.dto.response.LookupResponse
import org.teEcclesia.identity.service.ManageLookupService

@RestController
@RequestMapping("/api/v1/manage-lookups")
@PreAuthorize("hasRole('ADMIN')")
class ManageLookupController(
    private val manageLookupService: ManageLookupService
) {
    @PostMapping("/areas")
    fun createArea(
        @RequestBody request: AreaRequest,
    ): ResponseEntity<LookupResponse> {
        return ResponseEntity.ok(manageLookupService.createArea(request))
    }

    @PutMapping("/areas/{id}")
    fun updateArea(
        @PathVariable id: Long,
        @RequestBody request: AreaRequest,
    ): ResponseEntity<LookupResponse> {
        return ResponseEntity.ok(manageLookupService.updateArea(id, request))
    }

    @DeleteMapping("/areas/{id}")
    fun deleteArea(
        @PathVariable id: Long,
    ): ResponseEntity<Void> {
        manageLookupService.deleteArea(id)
        return ResponseEntity.noContent().build()
    }

    @PostMapping("/deacons-levels")
    fun createDeaconsLevel(
        @RequestBody request: DeaconsSchoolLevelRequest,
    ): ResponseEntity<LookupResponse> {
        return ResponseEntity.ok(manageLookupService.createDeaconsSchoolLevel(request))
    }

    @PutMapping("/deacons-levels/{id}")
    fun updateDeaconsLevel(
        @PathVariable id: Long,
        @RequestBody request: DeaconsSchoolLevelRequest,
    ): ResponseEntity<LookupResponse> {
        return ResponseEntity.ok(manageLookupService.updateDeaconsSchoolLevel(id, request))
    }

    @DeleteMapping("/deacons-levels/{id}")
    fun deleteDeaconsLevel(
        @PathVariable id: Long,
    ): ResponseEntity<Void> {
        manageLookupService.deleteDeaconsSchoolLevel(id)
        return ResponseEntity.noContent().build()
    }

    @PostMapping("/deacons-years")
    fun createDeaconsYear(
        @RequestBody request: DeaconsSchoolYearRequest,
    ): ResponseEntity<LookupResponse> {
        return ResponseEntity.ok(manageLookupService.createDeaconsSchoolYear(request))
    }

    @PutMapping("/deacons-years/{id}")
    fun updateDeaconsYear(
        @PathVariable id: Long,
        @RequestBody request: DeaconsSchoolYearRequest,
    ): ResponseEntity<LookupResponse> {
        return ResponseEntity.ok(manageLookupService.updateDeaconsSchoolYear(id, request))
    }

    @DeleteMapping("/deacons-years/{id}")
    fun deleteDeaconsYear(
        @PathVariable id: Long,
    ): ResponseEntity<Void> {
        manageLookupService.deleteDeaconsSchoolYear(id)
        return ResponseEntity.noContent().build()
    }
}
