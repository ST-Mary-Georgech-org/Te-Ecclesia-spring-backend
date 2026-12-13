package org.teEcclesia.materials.api.controller

import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.web.PageableDefault
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.teEcclesia.exams.api.dto.response.QuestionTopicResponse
import org.teEcclesia.materials.api.dto.request.OfflineSyncRequest
import org.teEcclesia.materials.api.dto.request.RecordMaterialInteractionRequest
import org.teEcclesia.materials.api.dto.response.MaterialToggleResponse
import org.teEcclesia.materials.api.dto.response.OfflineSyncResponse
import org.teEcclesia.materials.api.dto.response.StudentMaterialDetailsResponse
import org.teEcclesia.materials.api.dto.response.StudentMaterialProgressResponse
import org.teEcclesia.materials.api.dto.response.StudentMaterialSummaryResponse
import org.teEcclesia.materials.entity.enums.MaterialAttachmentType
import org.teEcclesia.materials.service.MaterialStudentService
import java.util.UUID

@RestController
@RequestMapping("/api/v1/materials")
class StudentMaterialController(
    private val materialStudentService: MaterialStudentService
) {

    @GetMapping
    fun getMaterialsPage(
        @AuthenticationPrincipal callerId: UUID,
        @RequestParam(required = false) levelId: Long?,
        @RequestParam(required = false) topicId: Long?,
        @RequestParam(required = false) lessonId: Long?,
        @RequestParam(required = false) attachmentType: MaterialAttachmentType?,
        @RequestParam(defaultValue = "false") bookmarkedOnly: Boolean,
        @RequestParam(required = false) studied: Boolean?,
        @RequestParam(required = false) search: String?,
        @PageableDefault(size = 20) pageable: Pageable
    ): ResponseEntity<Page<StudentMaterialSummaryResponse>> {
        return ResponseEntity.ok(
            materialStudentService.getMaterialsPage(
                callerId = callerId,
                levelId = levelId,
                topicId = topicId,
                lessonId = lessonId,
                attachmentType = attachmentType,
                bookmarkedOnly = bookmarkedOnly,
                studied = studied,
                search = search,
                pageable = pageable
            )
        )
    }

    @GetMapping("/{materialId}")
    fun getMaterialDetails(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable materialId: Long
    ): ResponseEntity<StudentMaterialDetailsResponse> {
        return ResponseEntity.ok(materialStudentService.getMaterialDetails(callerId, materialId))
    }

    @PostMapping("/{materialId}/interactions")
    fun recordInteraction(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable materialId: Long,
        @RequestBody request: RecordMaterialInteractionRequest
    ): ResponseEntity<Unit> {
        materialStudentService.recordInteraction(callerId, materialId, request)
        return ResponseEntity.noContent().build()
    }

    @PostMapping("/{materialId}/toggle-studied")
    fun toggleStudied(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable materialId: Long
    ): ResponseEntity<MaterialToggleResponse> {
        return ResponseEntity.ok(materialStudentService.toggleStudied(callerId, materialId))
    }

    @PostMapping("/{materialId}/toggle-bookmark")
    fun toggleBookmark(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable materialId: Long
    ): ResponseEntity<MaterialToggleResponse> {
        return ResponseEntity.ok(materialStudentService.toggleBookmark(callerId, materialId))
    }

    @GetMapping("/topics")
    fun getTopics(
        @AuthenticationPrincipal callerId: UUID,
        @RequestParam(required = false) levelId: Long?
    ): ResponseEntity<List<QuestionTopicResponse>> {
        return ResponseEntity.ok(materialStudentService.getTopicsForReader(callerId, levelId))
    }

    @GetMapping("/my-progress")
    fun getMyProgress(
        @AuthenticationPrincipal callerId: UUID,
        @RequestParam(required = false) levelId: Long?
    ): ResponseEntity<StudentMaterialProgressResponse> {
        return ResponseEntity.ok(materialStudentService.getMyProgress(callerId, levelId))
    }

    @PostMapping("/offline-sync")
    fun offlineSync(
        @AuthenticationPrincipal callerId: UUID,
        @RequestBody request: OfflineSyncRequest
    ): ResponseEntity<OfflineSyncResponse> {
        return ResponseEntity.ok(materialStudentService.offlineSync(callerId, request))
    }
}
