package org.teEcclesia.exams.api.controller

import jakarta.validation.Valid
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.teEcclesia.exams.api.dto.request.CreateExamRequest
import org.teEcclesia.exams.api.dto.request.GradeSubmissionRequest
import org.teEcclesia.exams.api.dto.request.UpdateAttemptMaxScoreRequest
import org.teEcclesia.exams.api.dto.response.AdminExamDetailResponse
import org.teEcclesia.exams.api.dto.response.AdminExamSubmissionsResponse
import org.teEcclesia.exams.api.dto.response.AdminExamSummaryResponse
import org.teEcclesia.exams.api.dto.response.AdminGradingLogResponse
import org.teEcclesia.exams.api.dto.response.AdminSubmissionDetailResponse
import org.teEcclesia.exams.api.dto.response.DeaconsSchoolLevelExamCountResponse
import org.teEcclesia.exams.api.dto.response.TakeExamResponse
import org.teEcclesia.exams.entity.enums.AdminSubmissionFilterStatus
import org.teEcclesia.exams.service.AdminExamService
import java.util.UUID

@RestController
@RequestMapping("/api/v1/exams/admin")
@PreAuthorize("hasRole('ADMIN')")
class AdminExamController(
    private val adminExamService: AdminExamService
) {

    @GetMapping("/levels")
    fun getLevelsWithExamCount(
        pageable: Pageable
    ): ResponseEntity<Page<DeaconsSchoolLevelExamCountResponse>> {
        return ResponseEntity.ok(adminExamService.getLevelsWithExamCount(pageable))
    }

    @GetMapping("/by-level/{levelId}")
    fun getExamsByLevel(
        @PathVariable levelId: Long,
        pageable: Pageable
    ): ResponseEntity<Page<AdminExamSummaryResponse>> {
        return ResponseEntity.ok(adminExamService.getExamsByLevel(levelId, pageable))
    }

    @PostMapping
    fun createExam(
        @AuthenticationPrincipal callerId: UUID,
        @Valid @RequestBody request: CreateExamRequest
    ): ResponseEntity<AdminExamDetailResponse> {
        return ResponseEntity.ok(adminExamService.createExam(callerId, request))
    }

    @GetMapping("/{examId}")
    fun getExamDetail(
        @PathVariable examId: Long
    ): ResponseEntity<AdminExamDetailResponse> {
        return ResponseEntity.ok(adminExamService.getExamDetail(examId))
    }

    @PutMapping("/{examId}")
    fun updateExam(
        @PathVariable examId: Long,
        @Valid @RequestBody request: CreateExamRequest
    ): ResponseEntity<AdminExamDetailResponse> {
        return ResponseEntity.ok(adminExamService.updateExam(examId, request))
    }

    @GetMapping("/{examId}/preview")
    fun previewExamAsStudent(
        @PathVariable examId: Long,
        @RequestHeader("X-App-Flavor", required = false) appFlavorHeader: String?
    ): ResponseEntity<TakeExamResponse> {
        return ResponseEntity.ok(adminExamService.previewExamAsStudent(examId, appFlavorHeader))
    }

    @GetMapping("/{examId}/submissions")
    fun getExamSubmissions(
        @PathVariable examId: Long,
        @RequestParam(defaultValue = "ALL") status: AdminSubmissionFilterStatus,
        pageable: Pageable
    ): ResponseEntity<AdminExamSubmissionsResponse> {
        return ResponseEntity.ok(adminExamService.getExamSubmissions(examId, status, pageable))
    }

    @GetMapping("/{examId}/submissions/{attemptId}")
    fun getSubmissionDetail(
        @PathVariable examId: Long,
        @PathVariable attemptId: UUID
    ): ResponseEntity<AdminSubmissionDetailResponse> {
        return ResponseEntity.ok(adminExamService.getSubmissionDetail(examId, attemptId))
    }

    @PutMapping("/{examId}/submissions/{attemptId}/grade")
    fun gradeSubmission(
        @AuthenticationPrincipal adminId: UUID,
        @PathVariable examId: Long,
        @PathVariable attemptId: UUID,
        @Valid @RequestBody request: GradeSubmissionRequest
    ): ResponseEntity<AdminSubmissionDetailResponse> {
        return ResponseEntity.ok(adminExamService.gradeSubmission(adminId, examId, attemptId, request))
    }

    @PostMapping("/{examId}/submissions/{attemptId}/archive")
    fun archiveSubmission(
        @AuthenticationPrincipal adminId: UUID,
        @PathVariable examId: Long,
        @PathVariable attemptId: UUID
    ): ResponseEntity<AdminSubmissionDetailResponse> {
        return ResponseEntity.ok(adminExamService.archiveSubmission(adminId, examId, attemptId))
    }

    @PostMapping("/{examId}/submissions/{attemptId}/unarchive")
    fun unarchiveSubmission(
        @AuthenticationPrincipal adminId: UUID,
        @PathVariable examId: Long,
        @PathVariable attemptId: UUID
    ): ResponseEntity<AdminSubmissionDetailResponse> {
        return ResponseEntity.ok(adminExamService.unarchiveSubmission(adminId, examId, attemptId))
    }

    @PutMapping("/{examId}/submissions/{attemptId}/max-score")
    fun updateAttemptMaxScore(
        @AuthenticationPrincipal adminId: UUID,
        @PathVariable examId: Long,
        @PathVariable attemptId: UUID,
        @Valid @RequestBody request: UpdateAttemptMaxScoreRequest
    ): ResponseEntity<AdminSubmissionDetailResponse> {
        return ResponseEntity.ok(adminExamService.updateAttemptMaxScore(adminId, examId, attemptId, request))
    }

    @GetMapping("/{examId}/submissions/{attemptId}/grading-history")
    fun getSubmissionGradingHistory(
        @PathVariable examId: Long,
        @PathVariable attemptId: UUID,
        pageable: Pageable
    ): ResponseEntity<Page<AdminGradingLogResponse>> {
        return ResponseEntity.ok(adminExamService.getSubmissionGradingHistory(examId, attemptId, pageable))
    }
}
