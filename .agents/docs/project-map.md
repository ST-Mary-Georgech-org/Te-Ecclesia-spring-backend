# Te-Ecclesia Spring Backend — Project Map

> Living architectural reference for `Te-Ecclesia-spring-backend`. Read this FIRST before exploring the codebase. Update this file whenever you add, rename, or remove modules, entities, controllers/endpoints, services, or shared utilities.

---

## 1. Module Inventory (`settings.gradle.kts`)

| Module | Package Root | Purpose |
| --- | --- | --- |
| `:app` | `org.teEcclesia` | Spring Boot entrypoint, global config, health & docs controllers |
| `:identity` | `org.teEcclesia.identity` | Auth/JWT, users, profiles, lookups, system settings, attendance, scheduled notifications |
| `:exams` | `org.teEcclesia.exams` | Online & direct-grade exams, question bank, topics/lessons, attempts, manual/auto grading, insights, gradebook, Excel export/import |
| `:materials` | `org.teEcclesia.materials` | Study materials, attachments, student interactions, storage quotas, scheduled publish |
| `:notifications` | `org.teEcclesia.notifications` | In-app notifications & FCM push delivery |
| `:storage` | `org.teEcclesia.storage` | S3/Spaces media storage (`ImageStorageService`, `ExamMediaStorageService`, `MaterialMediaStorageService`) |
| `:events` | `org.teEcclesia.events` | Internal Spring event contracts & publisher |
| `:i18n` | `org.teEcclesia.i18n` | `I18nService` + `messages.properties` (Arabic default), `messages_ar.properties`, `messages_en.properties` |
| `:audit` | `org.teEcclesia.audit` | Hibernate Envers audit log controller & service |
| `:http-client` | `org.teEcclesia` | Shared outbound HTTP client config |

---

## 2. Mandatory Wiring & Rule Checklists

### Adding i18n Keys (CRITICAL — enforced by Gradle `verifyI18nMessages`)
- Every `error.*`, `warning.*`, or `validation.*` key referenced in Kotlin MUST exist with identical key sets in ALL 3 files:
  - `i18n/src/main/resources/messages.properties` (Arabic default)
  - `i18n/src/main/resources/messages_ar.properties` (Arabic)
  - `i18n/src/main/resources/messages_en.properties` (English)
- Zero unused keys, zero missing keys, zero duplicates.
- Parameterized lookup: `i18nService.getMessage(key = "...", args = arrayOf(arg0, arg1))`.

### Adding an Endpoint / Service Feature
1. **Controller**: Versioned under `/api/v1/...`, secured with `@PreAuthorize(...)` + domain authorization service (e.g., `ExamAuthorizationService`, `MaterialAuthorizationService`), principal via `@AuthenticationPrincipal callerId: UUID`.
2. **Native IDs**: Accept `@PathVariable id: Long` or `UUID` directly — never `String`.
3. **DTOs**: 1 class per file; no `@NotNull` on non-nullable Kotlin properties; no arbitrary `= null` defaults; avoid `is...` boolean prefixes (or annotate with `@get:JsonProperty`).
4. **Entities**: All properties `val` (update via `.copy(...)`); `@Id` is strictly `UUID` or `Long`; link FKs with `repository.getReferenceById(id)`; never use `findAll()` without `Pageable`; never N+1 query in loops (use batch `findAllById` / `IN :ids`).
5. **Structure**: 1 class/enum per file (except `Exceptions.kt`), no `private` nested classes, `companion object` at the very bottom of class body, no inline comments.

---

## 3. Shared Utilities & Patterns

| Pattern / Utility | Reference Implementation | Notes |
| --- | --- | --- |
| **Streaming Excel Export** | `ExamExcelExportService`, `ManualGradeExcelService`, `AttendanceExcelExportService` | `SXSSFWorkbook(100)` + `dispose()` in `finally`, `sheet.isRightToLeft = true`, paginated DB reads (`PAGE_CHUNK_SIZE = 500`), Apache POI `5.4.1`, shared `ExamDurationFormatter` |
| **2-Step Excel Import** | `DirectGradeExcelImportService`, `ManualGradeExcelService`, `AdminQuestionImportService` | `POST .../import/preview` (multipart `.xlsx`, `<= 5 MB`, `WorkbookFactory` + `DataFormatter`, zero DB mutation) → `POST .../import/confirm` |
| **Exam Access Control** | `ExamAuthorizationService` | `ADMIN` = full access; `KHADEM` requires `canManageExams` + level scope |
| **Material Access Control** | `MaterialAuthorizationService` | `ADMIN` = full access; `KHADEM` requires `canManageMaterials` + level scope |
| **Grading Audit Trail** | `ExamGradingLog` + `ExamGradingLogItem` | Record on every manual grade, bulk Excel grade, max-score rescale, archive/unarchive |
| **Unit Testing** | MockK + Google Truth + JUnit 5 | See `ExamAuthorizationServiceTest`, `ManualGradeExcelServiceTest` |

---

## 4. Module Controllers, Services & Key Entities

### `:exams`
- **Controllers**:
  - `AdminExamController` (`/api/v1/exams/admin`): CRUD, submissions, single grading, archive/unarchive, max-score, grading-history, direct grades + template/preview, insights, gradebook, exam/level Excel export, **manual grading Excel export/preview/confirm** (`/{examId}/manual-grades/export-excel`, `/import/preview`, `/import/confirm`).
  - `AdminQuestionBankController` (`/api/v1/exams/admin/levels/{levelId}/...`): Topics, lessons, question bank CRUD, question Excel template/preview/confirm.
  - `AdminExamManagersController`: Servant exam/materials permissions.
  - `AdminExamResultReleaseController`: Publish/unpublish exam results.
  - `StudentExamController` (`/api/v1/exams`): My exams, start/solve, media upload, submit, my result.
- **Core Entities**: `Exam`, `ExamAttempt`, `ExamAttemptQuestion`, `ExamAnswer`, `QuestionBank`, `QuestionTopic`, `QuestionTopicLesson`, `ExamGradingLog`, `ExamGradingLogItem`.
- **Services**: `AdminExamService`, `StudentExamService`, `AdminQuestionBankService`, `AdminQuestionImportService`, `DirectGradeService`, `DirectGradeExcelImportService`, `ManualGradeExcelService`, `ExamExcelExportService`, `ExamInsightsService`, `ExamResultReleaseService`, `AdminExamManagersService`, `ExamAuthorizationService`.

### `:materials`
- **Controllers**: `AdminMaterialController`, `AdminMaterialStorageController`, `StudentMaterialController`.
- **Services**: `MaterialAdminService`, `MaterialStudentService`, `MaterialInsightsService`, `MaterialSchedulerService`, `MaterialScheduleDispatcher`, `MaterialStorageQuotaService`, `MaterialAuthorizationService`.

### `:identity`
- **Controllers**: `AuthController`, `UserController`, `ProfileController`, `AccountDeletionController`, `LookupController`, `ManageLookupController`, `SystemSettingController`, `AttendanceController`, `AdminNotificationController`, `AdminScheduledNotificationController`, `InternalAuthController`, `DevImpersonationController`.
- **Services**: `AuthService`, `UserService`, `AccountDeletionService`, `LookupService`, `ManageLookupService`, `ParentProfileService`, `SystemSettingService`, `AttendanceService`, `AttendanceExcelExportService`, `AdminNotificationService`, `ScheduledNotificationService`, `ScheduledNotificationDispatcher`, `EmailService`.

### `:notifications`, `:storage`, `:audit`
- `NotificationController` / `NotificationService` / `PushNotificationService`
- `ImageStorageService`, `ExamMediaStorageService`, `MaterialMediaStorageService`
- `AuditController` / `AuditService`

---

## 5. Build & Test Commands
- i18n integrity + exams tests: `./gradlew :i18n:test :exams:test`
- Focused test: `./gradlew :exams:test --tests "*ManualGradeExcelServiceTest"`
- Full build: `./gradlew build`
