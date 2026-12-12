package org.teEcclesia.exams.api.controller

import jakarta.validation.Valid
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.multipart.MultipartFile
import org.teEcclesia.exams.api.dto.request.RecordResourceInteractionRequest
import org.teEcclesia.exams.api.dto.request.SubmitExamRequest
import org.teEcclesia.exams.api.dto.response.ExamMediaUploadResponse
import org.teEcclesia.exams.api.dto.response.ExamSubmissionResponse
import org.teEcclesia.exams.api.dto.response.StudentExamResultDetailResponse
import org.teEcclesia.exams.api.dto.response.StudentExamSummaryResponse
import org.teEcclesia.exams.api.dto.response.TakeExamResponse
import org.teEcclesia.exams.service.StudentExamService
import java.util.UUID

@RestController
@RequestMapping("/api/v1/exams")
class StudentExamController(
    private val studentExamService: StudentExamService
) {

    @GetMapping("/my-exams")
    fun getMyExams(
        @AuthenticationPrincipal userId: UUID,
        pageable: Pageable
    ): ResponseEntity<Page<StudentExamSummaryResponse>> {
        return ResponseEntity.ok(studentExamService.getMyExams(userId, pageable))
    }

    @GetMapping("/{examId}/details")
    fun getExamDetails(
        @AuthenticationPrincipal userId: UUID,
        @PathVariable examId: Long,
        @RequestHeader("X-App-Flavor", required = false) appFlavor: String?
    ): ResponseEntity<TakeExamResponse> {
        return ResponseEntity.ok(studentExamService.getExamDetailsForSolving(userId, examId, appFlavor))
    }

    @PostMapping("/{examId}/questions/{questionId}/upload", consumes = [MediaType.MULTIPART_FORM_DATA_VALUE])
    fun uploadAnswerMedia(
        @AuthenticationPrincipal userId: UUID,
        @PathVariable examId: Long,
        @PathVariable questionId: Long,
        @RequestParam("file") file: MultipartFile
    ): ResponseEntity<ExamMediaUploadResponse> {
        return ResponseEntity.ok(studentExamService.uploadAnswerMedia(userId, examId, questionId, file))
    }

    @PostMapping("/{examId}/submit")
    fun submitExam(
        @AuthenticationPrincipal userId: UUID,
        @PathVariable examId: Long,
        @Valid @RequestBody request: SubmitExamRequest
    ): ResponseEntity<ExamSubmissionResponse> {
        return ResponseEntity.ok(studentExamService.submitExam(userId, examId, request))
    }

    @PostMapping("/{examId}/resource-interaction")
    fun recordResourceInteraction(
        @AuthenticationPrincipal userId: UUID,
        @PathVariable examId: Long,
        @Valid @RequestBody request: RecordResourceInteractionRequest
    ): ResponseEntity<Unit> {
        studentExamService.recordResourceLinkInteraction(userId, examId, request)
        return ResponseEntity.noContent().build()
    }

    @GetMapping("/{examId}/my-result")
    fun getMyResult(
        @AuthenticationPrincipal userId: UUID,
        @PathVariable examId: Long
    ): ResponseEntity<StudentExamResultDetailResponse> {
        return ResponseEntity.ok(studentExamService.getMyResult(userId, examId))
    }
}
