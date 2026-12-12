package org.teEcclesia.identity.api.controller

import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.web.bind.annotation.*
import org.teEcclesia.identity.api.dto.request.RegisterRequest
import org.teEcclesia.identity.api.dto.request.ActionReasonRequest
import org.teEcclesia.identity.api.dto.response.ProfileResponse
import org.teEcclesia.identity.entity.enums.UserStatus
import org.teEcclesia.identity.security.SecurityContextUtils
import org.teEcclesia.identity.service.UserService
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.teEcclesia.identity.api.dto.request.ParentProfileRequest
import org.teEcclesia.identity.api.dto.request.ApproveUserRequest
import org.teEcclesia.identity.api.dto.request.UserCodeRequest
import org.teEcclesia.identity.entity.enums.UserRole
import org.teEcclesia.identity.exception.UnauthorizedException
import org.springframework.http.MediaType
import org.springframework.web.multipart.MultipartFile
import jakarta.validation.Valid
import org.apache.logging.log4j.LogManager.getLogger
import org.apache.logging.log4j.Logger
import java.util.UUID

@RestController
@RequestMapping("/api/v1/users")
@PreAuthorize("hasAnyRole('ADMIN', 'KHADEM')")
class UserController(
    private val userService: UserService
) {

    val logger: Logger = getLogger(UserController::class.java)

    private fun authorizeAdminOrKhadem(callerId: UUID, requireApprovePermission: Boolean = false) {
        val tokenRole = SecurityContextUtils.getCurrentUserRole()
        if (tokenRole == UserRole.ADMIN) return
        if (tokenRole == UserRole.KHADEM && !requireApprovePermission) return

        val caller = userService.findProfileById(callerId)
        logger.info("Authorizing user with ID: $callerId, Role: ${caller.role}, Require Approve Permission: $requireApprovePermission")
        if (caller.role == UserRole.ADMIN) return
        
        if (caller.role == UserRole.KHADEM) {
            if (requireApprovePermission && caller.khademProfile?.canApproveRequests != true) {
                throw UnauthorizedException("error.permission.approve_requests")
            }
            return
        }
        
        throw UnauthorizedException("error.auth.unauthorized")
    }

    @GetMapping("/status/{status}")
    fun getUsersByStatus(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable status: UserStatus,
        @RequestParam(required = false) stageId: Long?,
        @RequestParam(required = false) yearId: Long?,
        @RequestParam(required = false) role: UserRole?,
        @RequestParam(required = false) search: String?,
        @RequestParam(required = false) deaconsSchoolLevelId: Long?,
        @RequestParam(required = false) deaconsSchoolYearId: Long?,
        pageable: Pageable
    ): ResponseEntity<Page<ProfileResponse>> {
        return ResponseEntity.ok(
            userService.getUsersByStatus(
                callerId,
                status,
                stageId,
                yearId,
                role,
                search,
                pageable,
                deaconsSchoolLevelId,
                deaconsSchoolYearId
            )
        )
    }

    @GetMapping("/{userId}")
    fun getUserById(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable userId: UUID
    ): ResponseEntity<ProfileResponse> {
        authorizeAdminOrKhadem(callerId)
        return ResponseEntity.ok(userService.getUserProfile(userId))
    }


    @PostMapping("/{userId}/approve", consumes = [MediaType.MULTIPART_FORM_DATA_VALUE])
    fun approveUser(
        @AuthenticationPrincipal callerId: UUID, 
        @PathVariable userId: UUID,
        @RequestPart("request", required = false) request: ApproveUserRequest?,
        @RequestPart("image", required = false) image: MultipartFile?,
        @RequestPart("identityDocument", required = false) identityDocument: MultipartFile?,
        @RequestPart("ordinationCertificate", required = false) ordinationCertificate: MultipartFile?
    ): ResponseEntity<Void> {
        authorizeAdminOrKhadem(callerId, requireApprovePermission = true)
        userService.approveUser(userId, request, image, identityDocument, ordinationCertificate, callerId = callerId)
        return ResponseEntity.ok().build()
    }

    @PatchMapping("/{userId}", consumes = [MediaType.MULTIPART_FORM_DATA_VALUE])
    fun updateUser(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable userId: UUID,
        @RequestPart("request") @Valid request: ApproveUserRequest,
        @RequestPart("image", required = false) image: MultipartFile?,
        @RequestPart("identityDocument", required = false) identityDocument: MultipartFile?,
        @RequestPart("ordinationCertificate", required = false) ordinationCertificate: MultipartFile?
    ): ResponseEntity<Void> {
        userService.updateUserByAdminOrKhadem(callerId, userId, request, image, identityDocument, ordinationCertificate)
        return ResponseEntity.ok().build()
    }

    @PutMapping("/{userId}/code")
    fun updateCode(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable userId: UUID,
        @RequestBody request: UserCodeRequest
    ): ResponseEntity<Void> {
        userService.updateCode(callerId, userId, request.code)
        return ResponseEntity.ok().build()
    }

    @PostMapping("/{userId}/reject")
    fun rejectUser(
        @AuthenticationPrincipal callerId: UUID, 
        @PathVariable userId: UUID,
        @RequestBody request: ActionReasonRequest
    ): ResponseEntity<Void> {
        authorizeAdminOrKhadem(callerId, requireApprovePermission = true)
        userService.rejectUser(userId, request.reason, callerId = callerId)
        return ResponseEntity.ok().build()
    }

    @PostMapping("/{userId}/ban")
    fun banUser(
        @AuthenticationPrincipal callerId: UUID, 
        @PathVariable userId: UUID,
        @RequestBody request: ActionReasonRequest
    ): ResponseEntity<Void> {
        authorizeAdminOrKhadem(callerId)
        userService.banUser(userId, request.reason, callerId = callerId)
        return ResponseEntity.ok().build()
    }

    @PostMapping("/makhdoom", consumes = [MediaType.MULTIPART_FORM_DATA_VALUE])
    fun createMakhdoom(
        @AuthenticationPrincipal callerId: UUID,
        @RequestPart("request") @Valid request: RegisterRequest,
        @RequestPart("image", required = false) image: MultipartFile?,
        @RequestPart("identityDocument", required = false) identityDocument: MultipartFile?
    ): ResponseEntity<Unit> {
        authorizeAdminOrKhadem(callerId)
        userService.createMakhdoomDirectly(callerId, request, image, identityDocument)
        return ResponseEntity.ok().build()
    }

    @PostMapping("/parent", consumes = [MediaType.MULTIPART_FORM_DATA_VALUE])
    fun createParent(
        @AuthenticationPrincipal callerId: UUID,
        @RequestPart("request") @Valid request: RegisterRequest,
        @RequestPart("image", required = false) image: MultipartFile?,
        @RequestPart("nationalIdImage", required = false) nationalIdImage: MultipartFile?
    ): ResponseEntity<Unit> {
        authorizeAdminOrKhadem(callerId)
        return ResponseEntity.ok(userService.createParentDirectly(request, image, nationalIdImage))
    }

    @PutMapping("/{id}/parent-profile")
    fun updateParentProfile(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable id: UUID,
        @RequestBody request: ParentProfileRequest
    ): ResponseEntity<Unit> {
        authorizeAdminOrKhadem(callerId)
        return ResponseEntity.ok(userService.updateParentProfile(id, request))
    }
}
