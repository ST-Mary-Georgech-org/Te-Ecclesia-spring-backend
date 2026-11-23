package org.teEcclesia.exams.api.controller

import jakarta.validation.Valid
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.teEcclesia.exams.api.dto.request.CreateExamRequest
import org.teEcclesia.exams.api.dto.response.AdminExamDetailResponse
import org.teEcclesia.exams.api.dto.response.AdminExamSummaryResponse
import org.teEcclesia.exams.api.dto.response.DeaconsSchoolLevelExamCountResponse
import org.teEcclesia.exams.service.AdminExamService
import org.teEcclesia.identity.entity.enums.UserRole
import org.teEcclesia.identity.exception.UnauthorizedException
import org.teEcclesia.identity.service.UserService
import java.util.UUID

@RestController
@RequestMapping("/api/v1/exams/admin")
class AdminExamController(
    private val adminExamService: AdminExamService,
    private val userService: UserService
) {

    private fun verifyAdmin(callerId: UUID) {
        val role = userService.findRoleById(callerId)
        if (role != UserRole.ADMIN) {
            throw UnauthorizedException("error.permission.admin_only")
        }
    }

    @GetMapping("/levels")
    fun getLevelsWithExamCount(
        @AuthenticationPrincipal callerId: UUID,
        pageable: Pageable
    ): ResponseEntity<Page<DeaconsSchoolLevelExamCountResponse>> {
        verifyAdmin(callerId)
        return ResponseEntity.ok(adminExamService.getLevelsWithExamCount(pageable))
    }

    @GetMapping("/by-level/{levelId}")
    fun getExamsByLevel(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable levelId: Long,
        pageable: Pageable
    ): ResponseEntity<Page<AdminExamSummaryResponse>> {
        verifyAdmin(callerId)
        return ResponseEntity.ok(adminExamService.getExamsByLevel(levelId, pageable))
    }

    @PostMapping
    fun createExam(
        @AuthenticationPrincipal callerId: UUID,
        @Valid @RequestBody request: CreateExamRequest
    ): ResponseEntity<AdminExamDetailResponse> {
        verifyAdmin(callerId)
        return ResponseEntity.ok(adminExamService.createExam(callerId, request))
    }
}

