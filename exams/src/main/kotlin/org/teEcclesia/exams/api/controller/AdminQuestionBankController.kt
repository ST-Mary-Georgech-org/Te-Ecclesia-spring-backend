package org.teEcclesia.exams.api.controller

import jakarta.validation.Valid
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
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
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.multipart.MultipartFile
import org.teEcclesia.exams.api.dto.request.ConfirmQuestionImportRequest
import org.teEcclesia.exams.api.dto.request.CreateQuestionTopicRequest
import org.teEcclesia.exams.api.dto.request.CreateTopicLessonRequest
import org.teEcclesia.exams.api.dto.request.SaveBankQuestionRequest
import org.teEcclesia.exams.api.dto.request.UpdateQuestionTopicRequest
import org.teEcclesia.exams.api.dto.request.UpdateTopicLessonRequest
import org.teEcclesia.exams.api.dto.response.AdminBankQuestionDetailResponse
import org.teEcclesia.exams.api.dto.response.AdminBankQuestionSummaryResponse
import org.teEcclesia.exams.api.dto.response.BankInventoryItemResponse
import org.teEcclesia.exams.api.dto.response.ConfirmQuestionImportResponse
import org.teEcclesia.exams.api.dto.response.ExamMediaUploadResponse
import org.teEcclesia.exams.api.dto.response.QuestionImportPreviewResponse
import org.teEcclesia.exams.api.dto.response.QuestionTopicLessonResponse
import org.teEcclesia.exams.api.dto.response.QuestionTopicResponse
import org.teEcclesia.exams.entity.enums.QuestionDifficulty
import org.teEcclesia.exams.entity.enums.QuestionType
import org.teEcclesia.exams.service.AdminQuestionBankService
import org.teEcclesia.exams.service.AdminQuestionImportService
import org.teEcclesia.exams.service.ExamAuthorizationService
import java.util.UUID

@RestController
@RequestMapping("/api/v1/exams/admin")
@PreAuthorize("hasAnyRole('ADMIN', 'KHADEM')")
class AdminQuestionBankController(
    private val adminQuestionBankService: AdminQuestionBankService,
    private val adminQuestionImportService: AdminQuestionImportService,
    private val examAuthorizationService: ExamAuthorizationService
) {

    @GetMapping("/levels/{levelId}/topics")
    fun getTopics(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable levelId: Long
    ): ResponseEntity<List<QuestionTopicResponse>> {
        examAuthorizationService.requireStudyLevelAccess(callerId, levelId)
        return ResponseEntity.ok(adminQuestionBankService.getTopics(levelId))
    }

    @PostMapping("/levels/{levelId}/topics")
    fun createTopic(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable levelId: Long,
        @Valid @RequestBody request: CreateQuestionTopicRequest
    ): ResponseEntity<QuestionTopicResponse> {
        examAuthorizationService.requireLevelAccess(callerId, levelId)
        return ResponseEntity.ok(adminQuestionBankService.createTopic(levelId, request))
    }

    @PutMapping("/levels/{levelId}/topics/{topicId}")
    fun updateTopic(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable levelId: Long,
        @PathVariable topicId: Long,
        @Valid @RequestBody request: UpdateQuestionTopicRequest
    ): ResponseEntity<QuestionTopicResponse> {
        examAuthorizationService.requireLevelAccess(callerId, levelId)
        return ResponseEntity.ok(adminQuestionBankService.updateTopic(levelId, topicId, request))
    }

    @DeleteMapping("/levels/{levelId}/topics/{topicId}")
    fun deleteTopic(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable levelId: Long,
        @PathVariable topicId: Long
    ): ResponseEntity<Unit> {
        examAuthorizationService.requireLevelAccess(callerId, levelId)
        adminQuestionBankService.deleteTopic(levelId, topicId)
        return ResponseEntity.noContent().build()
    }

    @PostMapping("/levels/{levelId}/topics/{topicId}/lessons")
    fun createTopicLesson(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable levelId: Long,
        @PathVariable topicId: Long,
        @Valid @RequestBody request: CreateTopicLessonRequest
    ): ResponseEntity<QuestionTopicLessonResponse> {
        examAuthorizationService.requireLevelAccess(callerId, levelId)
        return ResponseEntity.ok(adminQuestionBankService.createTopicLesson(levelId, topicId, request))
    }

    @PutMapping("/levels/{levelId}/topics/{topicId}/lessons/{lessonId}")
    fun updateTopicLesson(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable levelId: Long,
        @PathVariable topicId: Long,
        @PathVariable lessonId: Long,
        @Valid @RequestBody request: UpdateTopicLessonRequest
    ): ResponseEntity<QuestionTopicLessonResponse> {
        examAuthorizationService.requireLevelAccess(callerId, levelId)
        return ResponseEntity.ok(adminQuestionBankService.updateTopicLesson(levelId, topicId, lessonId, request))
    }

    @DeleteMapping("/levels/{levelId}/topics/{topicId}/lessons/{lessonId}")
    fun deleteTopicLesson(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable levelId: Long,
        @PathVariable topicId: Long,
        @PathVariable lessonId: Long
    ): ResponseEntity<Unit> {
        examAuthorizationService.requireLevelAccess(callerId, levelId)
        adminQuestionBankService.deleteTopicLesson(levelId, topicId, lessonId)
        return ResponseEntity.noContent().build()
    }

    @GetMapping("/levels/{levelId}/bank")
    fun getBankQuestions(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable levelId: Long,
        @RequestParam(required = false) topicId: Long?,
        @RequestParam(required = false) lessonId: Long?,
        @RequestParam(required = false) questionType: QuestionType?,
        @RequestParam(required = false) difficulty: QuestionDifficulty?,
        @RequestParam(required = false) search: String?,
        pageable: Pageable
    ): ResponseEntity<Page<AdminBankQuestionSummaryResponse>> {
        examAuthorizationService.requireLevelAccess(callerId, levelId)
        return ResponseEntity.ok(
            adminQuestionBankService.getBankQuestions(
                levelId = levelId,
                topicId = topicId,
                lessonId = lessonId,
                questionType = questionType,
                difficulty = difficulty,
                search = search,
                pageable = pageable
            )
        )
    }

    @GetMapping("/levels/{levelId}/bank/inventory")
    fun getBankInventory(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable levelId: Long
    ): ResponseEntity<List<BankInventoryItemResponse>> {
        examAuthorizationService.requireLevelAccess(callerId, levelId)
        return ResponseEntity.ok(adminQuestionBankService.getBankInventory(levelId))
    }

    @PostMapping("/levels/{levelId}/bank")
    fun createQuestion(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable levelId: Long,
        @Valid @RequestBody request: SaveBankQuestionRequest
    ): ResponseEntity<AdminBankQuestionDetailResponse> {
        examAuthorizationService.requireLevelAccess(callerId, levelId)
        return ResponseEntity.ok(adminQuestionBankService.createQuestion(callerId, levelId, request))
    }

    @GetMapping("/bank/{questionId}")
    fun getQuestionDetail(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable questionId: Long
    ): ResponseEntity<AdminBankQuestionDetailResponse> {
        examAuthorizationService.requireQuestionAccess(callerId, questionId)
        return ResponseEntity.ok(adminQuestionBankService.getQuestionDetail(questionId))
    }

    @PutMapping("/bank/{questionId}")
    fun updateQuestion(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable questionId: Long,
        @Valid @RequestBody request: SaveBankQuestionRequest
    ): ResponseEntity<AdminBankQuestionDetailResponse> {
        examAuthorizationService.requireQuestionAccess(callerId, questionId)
        return ResponseEntity.ok(adminQuestionBankService.updateQuestion(callerId, questionId, request))
    }

    @DeleteMapping("/bank/{questionId}")
    fun deleteQuestion(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable questionId: Long
    ): ResponseEntity<Unit> {
        examAuthorizationService.requireQuestionAccess(callerId, questionId)
        adminQuestionBankService.deleteQuestion(questionId)
        return ResponseEntity.noContent().build()
    }

    @PostMapping("/media", consumes = [MediaType.MULTIPART_FORM_DATA_VALUE])
    fun uploadQuestionMedia(
        @AuthenticationPrincipal callerId: UUID,
        @RequestParam("file") file: MultipartFile
    ): ResponseEntity<ExamMediaUploadResponse> {
        examAuthorizationService.requireAnyExamManagementAccess(callerId)
        return ResponseEntity.ok(adminQuestionBankService.uploadQuestionMedia(file))
    }

    @GetMapping("/levels/{levelId}/bank/import-template")
    fun downloadImportTemplate(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable levelId: Long
    ): ResponseEntity<ByteArray> {
        examAuthorizationService.requireLevelAccess(callerId, levelId)
        val bytes = adminQuestionImportService.generateTemplate(levelId)
        return ResponseEntity.ok()
            .header(
                HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"question-bank-template-level-$levelId.xlsx\""
            )
            .contentType(MediaType.parseMediaType(XLSX_CONTENT_TYPE))
            .body(bytes)
    }

    @PostMapping("/levels/{levelId}/bank/import/preview", consumes = [MediaType.MULTIPART_FORM_DATA_VALUE])
    fun previewImport(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable levelId: Long,
        @RequestParam("file") file: MultipartFile
    ): ResponseEntity<QuestionImportPreviewResponse> {
        examAuthorizationService.requireLevelAccess(callerId, levelId)
        return ResponseEntity.ok(adminQuestionImportService.previewImport(levelId, file))
    }

    @PostMapping("/levels/{levelId}/bank/import/confirm")
    fun confirmImport(
        @AuthenticationPrincipal callerId: UUID,
        @PathVariable levelId: Long,
        @Valid @RequestBody request: ConfirmQuestionImportRequest
    ): ResponseEntity<ConfirmQuestionImportResponse> {
        examAuthorizationService.requireLevelAccess(callerId, levelId)
        return ResponseEntity.ok(adminQuestionImportService.confirmImport(callerId, levelId, request))
    }

    private companion object {
        const val XLSX_CONTENT_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    }
}
