package org.teEcclesia.materials.api.controller

import jakarta.validation.Valid
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.web.PageableDefault
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RequestPart
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.multipart.MultipartFile
import org.teEcclesia.materials.api.dto.request.AddLinkAttachmentRequest
import org.teEcclesia.materials.api.dto.request.CreateMaterialRequest
import org.teEcclesia.materials.api.dto.request.PublishMaterialRequest
import org.teEcclesia.materials.api.dto.request.ReorderAttachmentsRequest
import org.teEcclesia.materials.api.dto.request.ScheduleMaterialRequest
import org.teEcclesia.materials.api.dto.request.UpdateMaterialAttachmentTitleRequest
import org.teEcclesia.materials.api.dto.request.UpdateMaterialRequest
import org.teEcclesia.materials.api.dto.response.AdminMaterialResponse
import org.teEcclesia.materials.api.dto.response.MaterialActivityLogResponse
import org.teEcclesia.materials.api.dto.response.MaterialAttachmentResponse
import org.teEcclesia.materials.api.dto.response.MaterialInsightsOverviewResponse
import org.teEcclesia.materials.api.dto.response.MaterialStudentInsightResponse
import org.teEcclesia.materials.entity.enums.MaterialAttachmentType
import org.teEcclesia.materials.entity.enums.MaterialStatus
import org.teEcclesia.materials.entity.enums.MaterialStudentFilterStatus
import org.teEcclesia.materials.service.MaterialAdminService
import org.teEcclesia.materials.service.MaterialInsightsService
import java.util.UUID

@RestController
@RequestMapping("/api/v1/materials/admin")
class AdminMaterialController(
    private val materialAdminService: MaterialAdminService,
    private val materialInsightsService: MaterialInsightsService
) {

    @PostMapping
    fun createMaterial(
        @AuthenticationPrincipal callerId: UUID,
        @Valid @RequestBody request: CreateMaterialRequest
    ): ResponseEntity<AdminMaterialResponse> {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(materialAdminService.createMaterial(callerId, request))
    }

    @PutMapping("/{materialId}")
    fun updateMaterial(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable materialId: Long,
        @Valid @RequestBody request: UpdateMaterialRequest
    ): ResponseEntity<AdminMaterialResponse> {
        return ResponseEntity.ok(materialAdminService.updateMaterial(callerId, materialId, request))
    }

    @GetMapping
    fun getMaterialsPage(
        @AuthenticationPrincipal callerId: UUID,
        @RequestParam levelId: Long,
        @RequestParam(required = false) status: MaterialStatus?,
        @RequestParam(required = false) topicId: Long?,
        @RequestParam(required = false) search: String?,
        @PageableDefault(size = 20) pageable: Pageable
    ): ResponseEntity<Page<AdminMaterialResponse>> {
        return ResponseEntity.ok(
            materialAdminService.getMaterialsPage(callerId, levelId, status, topicId, search, pageable)
        )
    }

    @GetMapping("/{materialId}")
    fun getMaterialDetails(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable materialId: Long
    ): ResponseEntity<AdminMaterialResponse> {
        return ResponseEntity.ok(materialAdminService.getMaterialDetails(callerId, materialId))
    }

    @DeleteMapping("/{materialId}")
    fun deleteMaterial(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable materialId: Long
    ): ResponseEntity<Unit> {
        materialAdminService.deleteMaterial(callerId, materialId)
        return ResponseEntity.noContent().build()
    }

    @PostMapping("/{materialId}/attachments/upload", consumes = [MediaType.MULTIPART_FORM_DATA_VALUE])
    fun uploadAttachment(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable materialId: Long,
        @RequestParam attachmentType: MaterialAttachmentType,
        @RequestParam title: String,
        @RequestParam(required = false) durationSeconds: Int?,
        @RequestPart("file") file: MultipartFile
    ): ResponseEntity<MaterialAttachmentResponse> {
        return ResponseEntity.status(HttpStatus.CREATED).body(
            materialAdminService.uploadAttachment(callerId, materialId, attachmentType, title, durationSeconds, file)
        )
    }

    @PostMapping("/{materialId}/attachments/link")
    fun addLinkAttachment(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable materialId: Long,
        @Valid @RequestBody request: AddLinkAttachmentRequest
    ): ResponseEntity<MaterialAttachmentResponse> {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(materialAdminService.addLinkAttachment(callerId, materialId, request))
    }

    @PutMapping("/{materialId}/attachments/reorder")
    fun reorderAttachments(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable materialId: Long,
        @Valid @RequestBody request: ReorderAttachmentsRequest
    ): ResponseEntity<List<MaterialAttachmentResponse>> {
        return ResponseEntity.ok(materialAdminService.reorderAttachments(callerId, materialId, request))
    }

    @PatchMapping("/{materialId}/attachments/{attachmentId}")
    fun updateAttachmentTitle(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable materialId: Long,
        @PathVariable attachmentId: Long,
        @Valid @RequestBody request: UpdateMaterialAttachmentTitleRequest
    ): ResponseEntity<MaterialAttachmentResponse> {
        return ResponseEntity.ok(materialAdminService.updateAttachmentTitle(callerId, materialId, attachmentId, request))
    }

    @DeleteMapping("/{materialId}/attachments/{attachmentId}")
    fun deleteAttachment(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable materialId: Long,
        @PathVariable attachmentId: Long
    ): ResponseEntity<Unit> {
        materialAdminService.deleteAttachment(callerId, materialId, attachmentId)
        return ResponseEntity.noContent().build()
    }

    @PostMapping("/{materialId}/publish")
    fun publishMaterial(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable materialId: Long,
        @RequestBody request: PublishMaterialRequest
    ): ResponseEntity<AdminMaterialResponse> {
        return ResponseEntity.ok(materialAdminService.publishMaterial(callerId, materialId, request))
    }

    @PostMapping("/{materialId}/notify")
    fun notifyPublishedMaterial(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable materialId: Long
    ): ResponseEntity<AdminMaterialResponse> {
        return ResponseEntity.ok(materialAdminService.notifyPublishedMaterial(callerId, materialId))
    }

    @PostMapping("/{materialId}/schedule")
    fun scheduleMaterial(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable materialId: Long,
        @RequestBody request: ScheduleMaterialRequest
    ): ResponseEntity<AdminMaterialResponse> {
        return ResponseEntity.ok(materialAdminService.scheduleMaterial(callerId, materialId, request))
    }

    @PostMapping("/{materialId}/unpublish")
    fun unpublishMaterial(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable materialId: Long
    ): ResponseEntity<AdminMaterialResponse> {
        return ResponseEntity.ok(materialAdminService.unpublishMaterial(callerId, materialId))
    }

    @PostMapping("/{materialId}/archive")
    fun archiveMaterial(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable materialId: Long
    ): ResponseEntity<AdminMaterialResponse> {
        return ResponseEntity.ok(materialAdminService.archiveMaterial(callerId, materialId))
    }

    @PostMapping("/{materialId}/unarchive")
    fun unarchiveMaterial(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable materialId: Long
    ): ResponseEntity<AdminMaterialResponse> {
        return ResponseEntity.ok(materialAdminService.unarchiveMaterial(callerId, materialId))
    }

    @PatchMapping("/{materialId}/pin")
    fun toggleAdminPin(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable materialId: Long
    ): ResponseEntity<AdminMaterialResponse> {
        return ResponseEntity.ok(materialAdminService.toggleAdminPin(callerId, materialId))
    }

    @GetMapping("/{materialId}/insights")
    fun getMaterialOverview(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable materialId: Long
    ): ResponseEntity<MaterialInsightsOverviewResponse> {
        return ResponseEntity.ok(materialInsightsService.getMaterialOverview(callerId, materialId))
    }

    @GetMapping("/{materialId}/students")
    fun getMaterialStudents(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable materialId: Long,
        @RequestParam(required = false) yearId: Long?,
        @RequestParam(defaultValue = "ALL") status: MaterialStudentFilterStatus,
        @RequestParam(required = false) search: String?,
        @PageableDefault(size = 20) pageable: Pageable
    ): ResponseEntity<Page<MaterialStudentInsightResponse>> {
        return ResponseEntity.ok(
            materialInsightsService.getMaterialStudents(callerId, materialId, yearId, status, search, pageable)
        )
    }

    @GetMapping("/{materialId}/activity-log")
    fun getMaterialActivityLog(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable materialId: Long,
        @PageableDefault(size = 20) pageable: Pageable
    ): ResponseEntity<Page<MaterialActivityLogResponse>> {
        return ResponseEntity.ok(materialInsightsService.getMaterialActivityLog(callerId, materialId, pageable))
    }

    @GetMapping("/levels/{levelId}/activity-log")
    fun getLevelActivityLog(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable levelId: Long,
        @PageableDefault(size = 20) pageable: Pageable
    ): ResponseEntity<Page<MaterialActivityLogResponse>> {
        return ResponseEntity.ok(materialInsightsService.getLevelActivityLog(callerId, levelId, pageable))
    }
}
