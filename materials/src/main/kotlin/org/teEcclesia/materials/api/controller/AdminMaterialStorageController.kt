package org.teEcclesia.materials.api.controller

import org.springframework.data.domain.Pageable
import org.springframework.data.web.PageableDefault
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.teEcclesia.materials.api.dto.response.StorageUsageResponse
import org.teEcclesia.materials.service.MaterialStorageQuotaService

@RestController
@RequestMapping("/api/v1/materials/admin/storage")
@PreAuthorize("hasRole('ADMIN')")
class AdminMaterialStorageController(
    private val materialStorageQuotaService: MaterialStorageQuotaService
) {

    @GetMapping
    fun getStorageUsage(
        @PageableDefault(size = 20) pageable: Pageable
    ): ResponseEntity<StorageUsageResponse> {
        return ResponseEntity.ok(materialStorageQuotaService.getStorageUsage(pageable))
    }
}
