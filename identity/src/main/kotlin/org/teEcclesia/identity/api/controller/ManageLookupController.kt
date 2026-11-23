package org.teEcclesia.identity.api.controller

import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.*
import java.util.UUID
import org.teEcclesia.identity.api.dto.request.*
import org.teEcclesia.identity.api.dto.response.LookupResponse
import org.teEcclesia.identity.entity.enums.UserRole
import org.teEcclesia.identity.exception.UnauthorizedException
import org.teEcclesia.identity.service.ManageLookupService
import org.teEcclesia.identity.service.UserService

@RestController
@RequestMapping("/api/v1/manage-lookups")
class ManageLookupController(
    private val manageLookupService: ManageLookupService,
    private val userService: UserService,
) {
    @PostMapping("/areas")
    fun createArea(
        @AuthenticationPrincipal callerId: UUID,
        @RequestBody request: AreaRequest,
    ): ResponseEntity<LookupResponse> {
        val callerRole = userService.findRoleById(callerId)
        if (callerRole != UserRole.ADMIN) {
            throw UnauthorizedException("error.permission.admin_only")
        }
        return ResponseEntity.ok(manageLookupService.createArea(request))
    }

    @PutMapping("/areas/{id}")
    fun updateArea(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable id: Long,
        @RequestBody request: AreaRequest,
        ): ResponseEntity<LookupResponse> {
        val callerRole = userService.findRoleById(callerId)
        if (callerRole != UserRole.ADMIN) {
            throw UnauthorizedException("error.permission.admin_only")
        }
        return ResponseEntity.ok(manageLookupService.updateArea(id, request))
    }

    @DeleteMapping("/areas/{id}")
    fun deleteArea(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable id: Long,
        ): ResponseEntity<Void> {
        val callerRole = userService.findRoleById(callerId)
        if (callerRole != UserRole.ADMIN) {
            throw UnauthorizedException("error.permission.admin_only")
        }
        manageLookupService.deleteArea(id)
        return ResponseEntity.noContent().build()
    }

    @PostMapping("/deacons-levels")
    fun createDeaconsLevel(
        @AuthenticationPrincipal callerId: UUID,
        @RequestBody request: DeaconsSchoolLevelRequest,
    ): ResponseEntity<LookupResponse> {
        val callerRole = userService.findRoleById(callerId)
        if (callerRole != UserRole.ADMIN) {
            throw UnauthorizedException("error.permission.admin_only")
        }
        return ResponseEntity.ok(manageLookupService.createDeaconsSchoolLevel(request))
    }

    @PutMapping("/deacons-levels/{id}")
    fun updateDeaconsLevel(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable id: Long,
        @RequestBody request: DeaconsSchoolLevelRequest,
    ): ResponseEntity<LookupResponse> {
        val callerRole = userService.findRoleById(callerId)
        if (callerRole != UserRole.ADMIN) {
            throw UnauthorizedException("error.permission.admin_only")
        }
        return ResponseEntity.ok(manageLookupService.updateDeaconsSchoolLevel(id, request))
    }

    @DeleteMapping("/deacons-levels/{id}")
    fun deleteDeaconsLevel(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable id: Long,
    ): ResponseEntity<Void> {
        val callerRole = userService.findRoleById(callerId)
        if (callerRole != UserRole.ADMIN) {
            throw UnauthorizedException("error.permission.admin_only")
        }
        manageLookupService.deleteDeaconsSchoolLevel(id)
        return ResponseEntity.noContent().build()
    }

    @PostMapping("/deacons-years")
    fun createDeaconsYear(
        @AuthenticationPrincipal callerId: UUID,
        @RequestBody request: DeaconsSchoolYearRequest,
    ): ResponseEntity<LookupResponse> {
        val callerRole = userService.findRoleById(callerId)
        if (callerRole != UserRole.ADMIN) {
            throw UnauthorizedException("error.permission.admin_only")
        }
        return ResponseEntity.ok(manageLookupService.createDeaconsSchoolYear(request))
    }

    @PutMapping("/deacons-years/{id}")
    fun updateDeaconsYear(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable id: Long,
        @RequestBody request: DeaconsSchoolYearRequest,
    ): ResponseEntity<LookupResponse> {
        val callerRole = userService.findRoleById(callerId)
        if (callerRole != UserRole.ADMIN) {
            throw UnauthorizedException("error.permission.admin_only")
        }
        return ResponseEntity.ok(manageLookupService.updateDeaconsSchoolYear(id, request))
    }

    @DeleteMapping("/deacons-years/{id}")
    fun deleteDeaconsYear(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable id: Long,
    ): ResponseEntity<Void> {
        val callerRole = userService.findRoleById(callerId)
        if (callerRole != UserRole.ADMIN) {
            throw UnauthorizedException("error.permission.admin_only")
        }
        manageLookupService.deleteDeaconsSchoolYear(id)
        return ResponseEntity.noContent().build()
    }
}
