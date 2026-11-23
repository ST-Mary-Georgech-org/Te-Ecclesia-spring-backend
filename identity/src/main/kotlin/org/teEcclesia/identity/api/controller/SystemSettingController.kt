package org.teEcclesia.identity.api.controller

import jakarta.validation.Valid
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.*
import org.teEcclesia.identity.api.dto.request.UpdateAcademicYearRequest
import org.teEcclesia.identity.api.dto.response.AcademicYearResponse
import org.teEcclesia.identity.service.SystemSettingService

@RestController
@RequestMapping("/api/v1/settings")
class SystemSettingController(
    private val systemSettingService: SystemSettingService
) {

    @GetMapping("/academic-year")
    fun getCurrentAcademicYear(): ResponseEntity<AcademicYearResponse> {
        val currentYear = systemSettingService.getCurrentAcademicYear()
        return ResponseEntity.ok(AcademicYearResponse(currentYear))
    }

    @PutMapping("/academic-year")
    @PreAuthorize("hasRole('ADMIN')")
    fun updateCurrentAcademicYear(
        @Valid @RequestBody request: UpdateAcademicYearRequest
    ): ResponseEntity<AcademicYearResponse> {
        systemSettingService.updateCurrentAcademicYear(request.year)
        return ResponseEntity.ok(AcademicYearResponse(request.year))
    }
}
