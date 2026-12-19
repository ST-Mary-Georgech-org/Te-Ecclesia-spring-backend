package org.teEcclesia.exams.api.controller

import jakarta.validation.Valid
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.http.ContentDisposition
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.multipart.MultipartFile
import org.teEcclesia.exams.api.dto.request.ConfirmManualGradeImportRequest
import org.teEcclesia.exams.api.dto.request.CreateExamRequest
import org.teEcclesia.exams.api.dto.request.GradeSubmissionRequest
import org.teEcclesia.exams.api.dto.request.SaveDirectGradesRequest
import org.teEcclesia.exams.api.dto.request.UpdateAttemptMaxScoreRequest
import org.teEcclesia.exams.api.dto.response.AdminExamDetailResponse
import org.teEcclesia.exams.api.dto.response.AdminExamSubmissionsResponse
import org.teEcclesia.exams.api.dto.response.AdminExamSummaryResponse
import org.teEcclesia.exams.api.dto.response.AdminGradingLogResponse
import org.teEcclesia.exams.api.dto.response.AdminSubmissionDetailResponse
import org.teEcclesia.exams.api.dto.response.DeaconsSchoolLevelExamCountResponse
import org.teEcclesia.exams.api.dto.response.DirectGradeImportPreviewResponse
import org.teEcclesia.exams.api.dto.response.ExamInsightsResponse
import org.teEcclesia.exams.api.dto.response.GradebookStudentResponse
import org.teEcclesia.exams.api.dto.response.ManualGradeImportConfirmResponse
import org.teEcclesia.exams.api.dto.response.ManualGradeImportPreviewResponse
import org.teEcclesia.exams.api.dto.response.SaveDirectGradesResponse
import org.teEcclesia.exams.api.dto.response.TakeExamResponse
import org.teEcclesia.exams.entity.enums.AdminSubmissionFilterStatus
import org.teEcclesia.exams.entity.enums.GradebookSortOption
import org.teEcclesia.exams.entity.enums.GradebookStudentStatus
import org.teEcclesia.exams.entity.enums.ManualGradingExportScope
import org.teEcclesia.exams.service.AdminExamService
import org.teEcclesia.exams.service.DirectGradeExcelImportService
import org.teEcclesia.exams.service.DirectGradeService
import org.teEcclesia.exams.service.ExamAuthorizationService
import org.teEcclesia.exams.service.ExamExcelExportService
import org.teEcclesia.exams.service.ExamInsightsService
import org.teEcclesia.exams.service.ManualGradeExcelService
import java.util.UUID

@RestController
@RequestMapping("/api/v1/exams/admin")
@PreAuthorize("hasAnyRole('ADMIN', 'KHADEM')")
class AdminExamController(
    private val adminExamService: AdminExamService,
    private val examAuthorizationService: ExamAuthorizationService,
    private val directGradeService: DirectGradeService,
    private val directGradeExcelImportService: DirectGradeExcelImportService,
    private val manualGradeExcelService: ManualGradeExcelService,
    private val examInsightsService: ExamInsightsService,
    private val examExcelExportService: ExamExcelExportService
) {

    @GetMapping("/levels")
    fun getLevelsWithExamCount(
        @AuthenticationPrincipal callerId: UUID,
        pageable: Pageable
    ): ResponseEntity<Page<DeaconsSchoolLevelExamCountResponse>> {
        val scope = examAuthorizationService.requireAnyStudyManagementAccess(callerId)
        return ResponseEntity.ok(adminExamService.getLevelsWithExamCount(pageable, scope))
    }

    @GetMapping("/by-level/{levelId}")
    fun getExamsByLevel(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable levelId: Long,
        pageable: Pageable
    ): ResponseEntity<Page<AdminExamSummaryResponse>> {
        examAuthorizationService.requireStudyLevelAccess(callerId, levelId)
        return ResponseEntity.ok(adminExamService.getExamsByLevel(levelId, pageable))
    }

    @PostMapping
    fun createExam(
        @AuthenticationPrincipal callerId: UUID,
        @Valid @RequestBody request: CreateExamRequest
    ): ResponseEntity<AdminExamDetailResponse> {
        examAuthorizationService.requireLevelAccess(callerId, request.levelId)
        return ResponseEntity.ok(adminExamService.createExam(callerId, request))
    }

    @GetMapping("/{examId}")
    fun getExamDetail(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable examId: Long
    ): ResponseEntity<AdminExamDetailResponse> {
        examAuthorizationService.requireExamAccess(callerId, examId)
        return ResponseEntity.ok(adminExamService.getExamDetail(examId))
    }

    @PutMapping("/{examId}")
    fun updateExam(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable examId: Long,
        @Valid @RequestBody request: CreateExamRequest
    ): ResponseEntity<AdminExamDetailResponse> {
        examAuthorizationService.requireExamAccess(callerId, examId)
        examAuthorizationService.requireLevelAccess(callerId, request.levelId)
        return ResponseEntity.ok(adminExamService.updateExam(examId, request))
    }

    @GetMapping("/{examId}/preview")
    fun previewExamAsStudent(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable examId: Long,
        @RequestHeader("X-App-Flavor", required = false) appFlavorHeader: String?
    ): ResponseEntity<TakeExamResponse> {
        examAuthorizationService.requireExamAccess(callerId, examId)
        return ResponseEntity.ok(adminExamService.previewExamAsStudent(examId, appFlavorHeader))
    }

    @GetMapping("/{examId}/submissions")
    fun getExamSubmissions(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable examId: Long,
        @RequestParam(defaultValue = "ALL") status: AdminSubmissionFilterStatus,
        pageable: Pageable
    ): ResponseEntity<AdminExamSubmissionsResponse> {
        examAuthorizationService.requireExamAccess(callerId, examId)
        return ResponseEntity.ok(adminExamService.getExamSubmissions(examId, status, pageable))
    }

    @GetMapping("/{examId}/submissions/{attemptId}")
    fun getSubmissionDetail(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable examId: Long,
        @PathVariable attemptId: UUID
    ): ResponseEntity<AdminSubmissionDetailResponse> {
        examAuthorizationService.requireExamAccess(callerId, examId)
        return ResponseEntity.ok(adminExamService.getSubmissionDetail(examId, attemptId))
    }

    @PutMapping("/{examId}/submissions/{attemptId}/grade")
    fun gradeSubmission(
        @AuthenticationPrincipal adminId: UUID,
        @PathVariable examId: Long,
        @PathVariable attemptId: UUID,
        @Valid @RequestBody request: GradeSubmissionRequest
    ): ResponseEntity<AdminSubmissionDetailResponse> {
        examAuthorizationService.requireExamAccess(adminId, examId)
        return ResponseEntity.ok(adminExamService.gradeSubmission(adminId, examId, attemptId, request))
    }

    @PostMapping("/{examId}/submissions/{attemptId}/archive")
    fun archiveSubmission(
        @AuthenticationPrincipal adminId: UUID,
        @PathVariable examId: Long,
        @PathVariable attemptId: UUID
    ): ResponseEntity<AdminSubmissionDetailResponse> {
        examAuthorizationService.requireExamAccess(adminId, examId)
        return ResponseEntity.ok(adminExamService.archiveSubmission(adminId, examId, attemptId))
    }

    @PostMapping("/{examId}/submissions/{attemptId}/unarchive")
    fun unarchiveSubmission(
        @AuthenticationPrincipal adminId: UUID,
        @PathVariable examId: Long,
        @PathVariable attemptId: UUID
    ): ResponseEntity<AdminSubmissionDetailResponse> {
        examAuthorizationService.requireExamAccess(adminId, examId)
        return ResponseEntity.ok(adminExamService.unarchiveSubmission(adminId, examId, attemptId))
    }

    @PutMapping("/{examId}/submissions/{attemptId}/max-score")
    fun updateAttemptMaxScore(
        @AuthenticationPrincipal adminId: UUID,
        @PathVariable examId: Long,
        @PathVariable attemptId: UUID,
        @Valid @RequestBody request: UpdateAttemptMaxScoreRequest
    ): ResponseEntity<AdminSubmissionDetailResponse> {
        examAuthorizationService.requireExamAccess(adminId, examId)
        return ResponseEntity.ok(adminExamService.updateAttemptMaxScore(adminId, examId, attemptId, request))
    }

    @GetMapping("/{examId}/submissions/{attemptId}/grading-history")
    fun getSubmissionGradingHistory(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable examId: Long,
        @PathVariable attemptId: UUID,
        pageable: Pageable
    ): ResponseEntity<Page<AdminGradingLogResponse>> {
        examAuthorizationService.requireExamAccess(callerId, examId)
        return ResponseEntity.ok(adminExamService.getSubmissionGradingHistory(examId, attemptId, pageable))
    }

    @PutMapping("/{examId}/direct-grades")
    fun saveDirectGrades(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable examId: Long,
        @Valid @RequestBody request: SaveDirectGradesRequest
    ): ResponseEntity<SaveDirectGradesResponse> {
        examAuthorizationService.requireExamAccess(callerId, examId)
        return ResponseEntity.ok(directGradeService.saveDirectGrades(callerId, examId, request))
    }

    @DeleteMapping("/{examId}/direct-grades/{studentId}")
    fun deleteDirectGrade(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable examId: Long,
        @PathVariable studentId: UUID
    ): ResponseEntity<Unit> {
        examAuthorizationService.requireExamAccess(callerId, examId)
        directGradeService.deleteDirectGrade(callerId, examId, studentId)
        return ResponseEntity.noContent().build()
    }

    @GetMapping("/{examId}/direct-grades/import-template")
    fun downloadDirectGradesImportTemplate(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable examId: Long
    ): ResponseEntity<ByteArray> {
        examAuthorizationService.requireExamAccess(callerId, examId)
        val bytes = directGradeExcelImportService.generateImportTemplate(examId)
        return excelResponse("direct-grades-template-exam-$examId.xlsx", bytes)
    }

    @PostMapping(
        value = ["/{examId}/direct-grades/import/preview"],
        consumes = [MediaType.MULTIPART_FORM_DATA_VALUE]
    )
    fun previewDirectGradesImport(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable examId: Long,
        @RequestParam("file") file: MultipartFile
    ): ResponseEntity<DirectGradeImportPreviewResponse> {
        examAuthorizationService.requireExamAccess(callerId, examId)
        return ResponseEntity.ok(directGradeExcelImportService.previewImport(examId, file))
    }

    @GetMapping("/{examId}/insights")
    fun getExamInsights(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable examId: Long
    ): ResponseEntity<ExamInsightsResponse> {
        examAuthorizationService.requireExamAccess(callerId, examId)
        return ResponseEntity.ok(examInsightsService.getExamInsights(examId))
    }

    @GetMapping("/{examId}/gradebook")
    fun getExamGradebook(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable examId: Long,
        @RequestParam(required = false) status: GradebookStudentStatus?,
        @RequestParam(required = false) yearId: Long?,
        @RequestParam(required = false) search: String?,
        @RequestParam(defaultValue = "NAME_ASC") sortBy: GradebookSortOption,
        pageable: Pageable
    ): ResponseEntity<Page<GradebookStudentResponse>> {
        examAuthorizationService.requireExamAccess(callerId, examId)
        return ResponseEntity.ok(
            examInsightsService.getExamGradebook(
                examId = examId,
                status = status,
                yearId = yearId,
                search = search,
                sort = sortBy,
                pageable = pageable
            )
        )
    }

    @GetMapping("/{examId}/export-excel")
    fun exportExamExcel(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable examId: Long
    ): ResponseEntity<ByteArray> {
        examAuthorizationService.requireExamAccess(callerId, examId)
        val bytes = examExcelExportService.exportExamExcel(examId)
        return excelResponse("exam-$examId-grades.xlsx", bytes)
    }

    @GetMapping("/levels/{levelId}/export-excel")
    fun exportLevelExcel(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable levelId: Long,
        @RequestParam(required = false) yearId: Long?
    ): ResponseEntity<ByteArray> {
        examAuthorizationService.requireLevelAccess(callerId, levelId)
        val bytes = examExcelExportService.exportLevelExcel(levelId, yearId)
        return excelResponse("level-$levelId-gradebook.xlsx", bytes)
    }

    @GetMapping("/{examId}/manual-grades/export-excel")
    fun exportManualGradingExcel(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable examId: Long,
        @RequestParam(defaultValue = "PENDING_ONLY") scope: ManualGradingExportScope,
        @RequestParam(defaultValue = "true") hideStudentIdentity: Boolean
    ): ResponseEntity<ByteArray> {
        examAuthorizationService.requireExamAccess(callerId, examId)
        val bytes = manualGradeExcelService.exportManualGradingSheet(examId, scope, hideStudentIdentity)
        val suffix = if (hideStudentIdentity) "manual-grading-anonymous" else "manual-grading"
        return excelResponse("exam-$examId-$suffix.xlsx", bytes)
    }

    @PostMapping(
        "/{examId}/manual-grades/import/preview",
        consumes = [MediaType.MULTIPART_FORM_DATA_VALUE]
    )
    fun previewManualGradesExcelImport(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable examId: Long,
        @RequestParam("file") file: MultipartFile
    ): ResponseEntity<ManualGradeImportPreviewResponse> {
        examAuthorizationService.requireExamAccess(callerId, examId)
        return ResponseEntity.ok(manualGradeExcelService.previewImport(examId, file))
    }

    @PostMapping("/{examId}/manual-grades/import/confirm")
    fun confirmManualGradesExcelImport(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable examId: Long,
        @Valid @RequestBody request: ConfirmManualGradeImportRequest
    ): ResponseEntity<ManualGradeImportConfirmResponse> {
        examAuthorizationService.requireExamAccess(callerId, examId)
        return ResponseEntity.ok(manualGradeExcelService.confirmImport(callerId, examId, request))
    }

    private fun excelResponse(filename: String, bytes: ByteArray): ResponseEntity<ByteArray> {
        val headers = HttpHeaders().apply {
            contentType = EXCEL_MEDIA_TYPE
            contentDisposition = ContentDisposition.attachment().filename(filename).build()
        }
        return ResponseEntity.ok().headers(headers).body(bytes)
    }

    companion object {
        private val EXCEL_MEDIA_TYPE = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        )
    }
}
