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
import org.teEcclesia.exams.api.dto.request.SubmitExamRequest
import org.teEcclesia.exams.api.dto.response.ExamSubmissionResponse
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
        @PathVariable examId: Long
    ): ResponseEntity<TakeExamResponse> {
        return ResponseEntity.ok(studentExamService.getExamDetailsForSolving(userId, examId))
    }

    @PostMapping("/{examId}/submit")
    fun submitExam(
        @AuthenticationPrincipal userId: UUID,
        @PathVariable examId: Long,
        @Valid @RequestBody request: SubmitExamRequest
    ): ResponseEntity<ExamSubmissionResponse> {
        return ResponseEntity.ok(studentExamService.submitExam(userId, examId, request))
    }
}

