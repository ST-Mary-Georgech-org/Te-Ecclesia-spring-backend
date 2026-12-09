package org.teEcclesia.exams.api.controller

import jakarta.validation.Valid
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.teEcclesia.exams.api.dto.request.PublishExamResultsRequest
import org.teEcclesia.exams.api.dto.response.ExamResultReleaseStatusResponse
import org.teEcclesia.exams.service.ExamResultReleaseService
import java.util.UUID

@RestController
@RequestMapping("/api/v1/exams/admin")
@PreAuthorize("hasAnyRole('ADMIN', 'KHADEM')")
class AdminExamResultReleaseController(
    private val examResultReleaseService: ExamResultReleaseService
) {

    @PostMapping("/{examId}/publish-results")
    fun publishResults(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable examId: Long,
        @Valid @RequestBody request: PublishExamResultsRequest
    ): ResponseEntity<ExamResultReleaseStatusResponse> {
        return ResponseEntity.ok(examResultReleaseService.publishResults(callerId, examId, request))
    }

    @PostMapping("/{examId}/unpublish-results")
    fun unpublishResults(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable examId: Long
    ): ResponseEntity<ExamResultReleaseStatusResponse> {
        return ResponseEntity.ok(examResultReleaseService.unpublishResults(callerId, examId))
    }
}
