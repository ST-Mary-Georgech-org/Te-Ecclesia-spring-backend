package org.teEcclesia.exams.api.controller

import jakarta.validation.Valid
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.teEcclesia.exams.api.dto.request.UpdateExamManagerPermissionsRequest
import org.teEcclesia.exams.api.dto.response.ExamManagerResponse
import org.teEcclesia.exams.service.AdminExamManagersService
import java.util.UUID

@RestController
@RequestMapping("/api/v1/exams/admin/managers")
@PreAuthorize("hasRole('ADMIN')")
class AdminExamManagersController(
    private val adminExamManagersService: AdminExamManagersService
) {

    @GetMapping
    fun getExamManagers(
        @RequestParam(required = false) search: String?,
        @RequestParam(defaultValue = "false") includeAllServants: Boolean,
        pageable: Pageable
    ): ResponseEntity<Page<ExamManagerResponse>> {
        return ResponseEntity.ok(adminExamManagersService.getExamManagers(search, includeAllServants, pageable))
    }

    @GetMapping("/{userId}")
    fun getExamManager(
        @PathVariable userId: UUID
    ): ResponseEntity<ExamManagerResponse> {
        return ResponseEntity.ok(adminExamManagersService.getExamManager(userId))
    }

    @PutMapping("/{userId}")
    fun updateExamManagerPermissions(
        @PathVariable userId: UUID,
        @Valid @RequestBody request: UpdateExamManagerPermissionsRequest
    ): ResponseEntity<ExamManagerResponse> {
        return ResponseEntity.ok(adminExamManagersService.updateExamManagerPermissions(userId, request))
    }
}
