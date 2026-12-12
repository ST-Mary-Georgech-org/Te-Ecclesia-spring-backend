package org.teEcclesia.identity.integration

import com.fasterxml.jackson.databind.ObjectMapper
import com.google.common.truth.Truth.assertThat
import jakarta.persistence.EntityManager
import org.apache.poi.ss.usermodel.WorkbookFactory
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.data.domain.PageRequest
import org.springframework.http.MediaType
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.request
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.transaction.support.TransactionTemplate
import org.springframework.web.context.WebApplicationContext
import org.teEcclesia.identity.IdentityTestApplication
import org.teEcclesia.identity.attendance.dto.AttendanceExportRequest
import org.teEcclesia.identity.attendance.entity.ChurchService
import org.teEcclesia.identity.attendance.entity.EventAttendee
import org.teEcclesia.identity.attendance.entity.ServiceEvent
import org.teEcclesia.identity.attendance.enums.AttendanceExportAudience
import org.teEcclesia.identity.attendance.enums.AttendanceExportScope
import org.teEcclesia.identity.attendance.repository.ChurchServiceRepository
import org.teEcclesia.identity.attendance.repository.EventAttendeeRepository
import org.teEcclesia.identity.attendance.repository.ServiceEventRepository
import org.teEcclesia.identity.attendance.service.AttendanceExcelExportService
import org.teEcclesia.identity.attendance.service.AttendanceService
import org.teEcclesia.identity.entity.KhademProfile
import org.teEcclesia.identity.entity.MakhdoomProfile
import org.teEcclesia.identity.entity.User
import org.teEcclesia.identity.entity.enums.Gender
import org.teEcclesia.identity.entity.enums.ShamamsaStudyStatus
import org.teEcclesia.identity.entity.enums.UserRole
import org.teEcclesia.identity.entity.enums.UserStatus
import org.teEcclesia.identity.entity.lookups.EducationalStage
import org.teEcclesia.identity.entity.lookups.EducationalYear
import org.teEcclesia.identity.exception.InvalidAttendanceExportException
import org.teEcclesia.identity.exception.UnauthorizedException
import org.teEcclesia.identity.repository.EducationalStageRepository
import org.teEcclesia.identity.repository.EducationalYearRepository
import org.teEcclesia.identity.repository.UserRepository
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

@SpringBootTest(classes = [IdentityTestApplication::class])
@ActiveProfiles("test")
@TestPropertySource(
    properties = [
        "spring.datasource.url=jdbc:h2:mem:attendance_excel_export_int_test;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect"
    ]
)
class AttendanceExcelExportIntegrationTest {

    @Autowired private lateinit var exportService: AttendanceExcelExportService
    @Autowired private lateinit var attendanceService: AttendanceService
    @Autowired private lateinit var webApplicationContext: WebApplicationContext
    @Autowired private lateinit var objectMapper: ObjectMapper
    @Autowired private lateinit var entityManager: EntityManager
    @Autowired private lateinit var transactionTemplate: TransactionTemplate

    private lateinit var mockMvc: MockMvc

    @Autowired private lateinit var userRepository: UserRepository
    @Autowired private lateinit var stageRepository: EducationalStageRepository
    @Autowired private lateinit var yearRepository: EducationalYearRepository
    @Autowired private lateinit var churchServiceRepository: ChurchServiceRepository
    @Autowired private lateinit var serviceEventRepository: ServiceEventRepository
    @Autowired private lateinit var eventAttendeeRepository: EventAttendeeRepository

    private lateinit var admin: User
    private lateinit var khademA: User
    private lateinit var khademB: User

    private lateinit var stage1: EducationalStage
    private lateinit var stage2: EducationalStage
    private lateinit var stage3: EducationalStage
    private lateinit var years: List<EducationalYear>

    private lateinit var service1: ChurchService
    private lateinit var service2: ChurchService
    private lateinit var service3: ChurchService

    private lateinit var service1Events: List<ServiceEvent>
    private lateinit var service2Events: List<ServiceEvent>
    private lateinit var service3Events: List<ServiceEvent>

    private lateinit var activeUsers: List<User>

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build()
        cleanAll()
        seedRealisticDataset()
    }

    @AfterEach
    fun tearDown() {
        SecurityContextHolder.clearContext()
        cleanAll()
    }

    @Test
    fun `full service all matching users with stage and year filter writes accurate matrix and excludes deleted or pending`() {
        setAuth(admin.id, UserRole.ADMIN)
        val stage1Year1 = years[0]
        val request = AttendanceExportRequest(
            scope = AttendanceExportScope.FULL_SERVICE,
            serviceId = service1.id,
            eventIds = null,
            fromDate = null,
            toDate = null,
            audience = AttendanceExportAudience.ALL_MATCHING_USERS,
            roles = listOf(UserRole.MAKHDOOM),
            educationalStageIds = listOf(stage1.id),
            educationalYearIds = listOf(stage1Year1.id)
        )

        val bytes = exportToBytes(admin.id, request)
        WorkbookFactory.create(ByteArrayInputStream(bytes)).use { workbook ->
            val sheet = workbook.getSheetAt(0)
            assertThat(sheet.isRightToLeft).isTrue()

            val headerRow = sheet.getRow(0)
            assertThat(headerRow.getCell(0).stringCellValue).isEqualTo("#")
            assertThat(headerRow.getCell(6 + service1Events.size).stringCellValue).isEqualTo("الحضور (Count)")
            assertThat(headerRow.getCell(7 + service1Events.size).stringCellValue).isEqualTo("النسبة %")

            // 16 active MAKHDOOM users in stage1 + year1 (4 of the 20 in year1 are KHADEM), excluding deleted & pending
            val totalDataRows = sheet.lastRowNum - 1
            assertThat(totalDataRows).isEqualTo(16)

            var zeroAttendanceRows = 0
            for (r in 1..16) {
                val row = sheet.getRow(r)
                val countText = row.getCell(6 + service1Events.size).stringCellValue
                assertThat(countText).endsWith(" / ${service1Events.size}")
                if (countText.startsWith("0 /")) {
                    zeroAttendanceRows++
                }
            }
            assertThat(zeroAttendanceRows).isGreaterThan(0)

            val totalRow = sheet.getRow(sheet.lastRowNum)
            assertThat(totalRow.getCell(2).stringCellValue).isEqualTo("الإجمالي (Total)")
            assertThat(totalRow.getCell(3).numericCellValue).isEqualTo(16.0)
            for (i in service1Events.indices) {
                assertThat(totalRow.getCell(6 + i).stringCellValue).endsWith(" / 16")
            }
        }
    }

    @Test
    fun `attendees only excludes zero attendance users while preserving exact counts`() {
        setAuth(admin.id, UserRole.ADMIN)
        val stage1Year1 = years[0]
        val request = AttendanceExportRequest(
            scope = AttendanceExportScope.FULL_SERVICE,
            serviceId = service1.id,
            eventIds = null,
            fromDate = null,
            toDate = null,
            audience = AttendanceExportAudience.ATTENDEES_ONLY,
            roles = listOf(UserRole.MAKHDOOM),
            educationalStageIds = listOf(stage1.id),
            educationalYearIds = listOf(stage1Year1.id)
        )

        val bytes = exportToBytes(admin.id, request)
        WorkbookFactory.create(ByteArrayInputStream(bytes)).use { workbook ->
            val sheet = workbook.getSheetAt(0)
            val totalDataRows = sheet.lastRowNum - 1
            assertThat(totalDataRows).isLessThan(20)
            assertThat(totalDataRows).isGreaterThan(0)

            for (r in 1..totalDataRows) {
                val countText = sheet.getRow(r).getCell(6 + service1Events.size).stringCellValue
                assertThat(countText).doesNotMatch("^0 /.*")
            }
        }
    }

    @Test
    fun `full service with date range filters events chronologically`() {
        setAuth(admin.id, UserRole.ADMIN)
        val request = AttendanceExportRequest(
            scope = AttendanceExportScope.FULL_SERVICE,
            serviceId = service1.id,
            eventIds = null,
            fromDate = LocalDate.of(2026, 10, 5),
            toDate = LocalDate.of(2026, 10, 15),
            audience = AttendanceExportAudience.ATTENDEES_ONLY,
            roles = null,
            educationalStageIds = null,
            educationalYearIds = null
        )

        val bytes = exportToBytes(admin.id, request)
        WorkbookFactory.create(ByteArrayInputStream(bytes)).use { workbook ->
            val sheet = workbook.getSheetAt(0)
            val headerRow = sheet.getRow(0)
            // service1 has 4 events: Oct 1, Oct 6, Oct 12, Oct 20 -> 2 events in [Oct 5, Oct 15]
            val eventColCount = headerRow.lastCellNum - 8
            assertThat(eventColCount).isEqualTo(2)
            assertThat(headerRow.getCell(6).stringCellValue).contains("2026-10-06")
            assertThat(headerRow.getCell(7).stringCellValue).contains("2026-10-12")
        }
    }

    @Test
    fun `selected events across multiple services includes service names in headers`() {
        setAuth(admin.id, UserRole.ADMIN)
        val crossEvents = listOf(service1Events[0].id, service2Events[0].id, service3Events[0].id)
        val request = AttendanceExportRequest(
            scope = AttendanceExportScope.SELECTED_EVENTS,
            serviceId = null,
            eventIds = crossEvents,
            fromDate = null,
            toDate = null,
            audience = AttendanceExportAudience.ATTENDEES_ONLY,
            roles = null,
            educationalStageIds = null,
            educationalYearIds = null
        )

        val bytes = exportToBytes(admin.id, request)
        WorkbookFactory.create(ByteArrayInputStream(bytes)).use { workbook ->
            val sheet = workbook.getSheetAt(0)
            val headerRow = sheet.getRow(0)
            assertThat(headerRow.lastCellNum - 8).isEqualTo(3)
            val eventHeaders = (6..8).map { headerRow.getCell(it).stringCellValue }
            assertThat(eventHeaders.any { it.contains("اجتماع ابتدائي") }).isTrue()
            assertThat(eventHeaders.any { it.contains("اجتماع إعدادي") }).isTrue()
            assertThat(eventHeaders.any { it.contains("مدرسة الشمامسة") }).isTrue()
        }
    }

    @Test
    fun `khadem authorization succeeds for managed service and rejects unmanaged service or cross service`() {
        setAuth(khademA.id, UserRole.KHADEM)

        val allowedReq = AttendanceExportRequest(
            scope = AttendanceExportScope.FULL_SERVICE,
            serviceId = service1.id,
            eventIds = null,
            fromDate = null,
            toDate = null,
            audience = AttendanceExportAudience.ATTENDEES_ONLY,
            roles = null,
            educationalStageIds = null,
            educationalYearIds = null
        )
        val bytes = exportToBytes(khademA.id, allowedReq)
        assertThat(bytes.size).isGreaterThan(0)

        val forbiddenServiceReq = allowedReq.copy(serviceId = service2.id)
        assertThrows<UnauthorizedException> {
            exportService.prepareExport(khademA.id, forbiddenServiceReq)
        }

        val forbiddenCrossReq = AttendanceExportRequest(
            scope = AttendanceExportScope.SELECTED_EVENTS,
            serviceId = null,
            eventIds = listOf(service1Events[0].id, service2Events[0].id),
            fromDate = null,
            toDate = null,
            audience = AttendanceExportAudience.ATTENDEES_ONLY,
            roles = null,
            educationalStageIds = null,
            educationalYearIds = null
        )
        assertThrows<UnauthorizedException> {
            exportService.prepareExport(khademA.id, forbiddenCrossReq)
        }

        val managedEvents = attendanceService.searchEvents(
            query = null,
            serviceId = null,
            fromDate = null,
            toDate = null,
            pageable = PageRequest.of(0, 50),
            managedOnly = true,
            callerId = khademA.id
        )
        assertThat(managedEvents.content.map { it.serviceId }.distinct()).containsExactly(service1.id)
    }

    @Test
    fun `edge cases throw validation exceptions and http endpoint enforces status codes`() {
        setAuth(admin.id, UserRole.ADMIN)

        assertThrows<InvalidAttendanceExportException> {
            exportService.prepareExport(
                admin.id,
                AttendanceExportRequest(
                    scope = AttendanceExportScope.FULL_SERVICE,
                    serviceId = service1.id,
                    eventIds = null,
                    fromDate = LocalDate.of(2026, 12, 10),
                    toDate = LocalDate.of(2026, 12, 1),
                    audience = AttendanceExportAudience.ALL_MATCHING_USERS,
                    roles = null,
                    educationalStageIds = null,
                    educationalYearIds = null
                )
            )
        }

        assertThrows<InvalidAttendanceExportException> {
            exportService.prepareExport(
                admin.id,
                AttendanceExportRequest(
                    scope = AttendanceExportScope.FULL_SERVICE,
                    serviceId = service1.id,
                    eventIds = null,
                    fromDate = LocalDate.of(2025, 1, 1),
                    toDate = LocalDate.of(2025, 1, 2),
                    audience = AttendanceExportAudience.ALL_MATCHING_USERS,
                    roles = null,
                    educationalStageIds = null,
                    educationalYearIds = null
                )
            )
        }

        val tooManyIds = (1L..251L).toList()
        assertThrows<InvalidAttendanceExportException> {
            exportService.prepareExport(
                admin.id,
                AttendanceExportRequest(
                    scope = AttendanceExportScope.SELECTED_EVENTS,
                    serviceId = null,
                    eventIds = tooManyIds,
                    fromDate = null,
                    toDate = null,
                    audience = AttendanceExportAudience.ALL_MATCHING_USERS,
                    roles = null,
                    educationalStageIds = null,
                    educationalYearIds = null
                )
            )
        }

        val mvcResult = mockMvc.perform(
            post("/api/v1/attendance/export-excel")
                .principal(UsernamePasswordAuthenticationToken(admin.id, null, listOf(SimpleGrantedAuthority("ROLE_ADMIN"))))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        AttendanceExportRequest(
                            scope = AttendanceExportScope.FULL_SERVICE,
                            serviceId = service1.id,
                            eventIds = null,
                            fromDate = null,
                            toDate = null,
                            audience = AttendanceExportAudience.ATTENDEES_ONLY,
                            roles = null,
                            educationalStageIds = null,
                            educationalYearIds = null
                        )
                    )
                )
        )
            .andExpect(request().asyncStarted())
            .andReturn()

        val completed = mockMvc.perform(asyncDispatch(mvcResult))
            .andExpect(status().isOk)
            .andReturn()

        WorkbookFactory.create(ByteArrayInputStream(completed.response.contentAsByteArray)).use { wb ->
            assertThat(wb.numberOfSheets).isEqualTo(1)
        }
    }

    @Test
    fun `multi chunk streaming produces identical deterministic order and totals across chunk boundaries`() {
        setAuth(admin.id, UserRole.ADMIN)
        val request = AttendanceExportRequest(
            scope = AttendanceExportScope.FULL_SERVICE,
            serviceId = service1.id,
            eventIds = null,
            fromDate = null,
            toDate = null,
            audience = AttendanceExportAudience.ALL_MATCHING_USERS,
            roles = null,
            educationalStageIds = null,
            educationalYearIds = null
        )

        val singleChunkBytes = exportToBytes(admin.id, request, chunkSize = 500)
        val multiChunkBytes = exportToBytes(admin.id, request, chunkSize = 25)

        WorkbookFactory.create(ByteArrayInputStream(singleChunkBytes)).use { wb1 ->
            WorkbookFactory.create(ByteArrayInputStream(multiChunkBytes)).use { wb2 ->
                val s1 = wb1.getSheetAt(0)
                val s2 = wb2.getSheetAt(0)
                assertThat(s2.lastRowNum).isEqualTo(s1.lastRowNum)
                // 120 seeded users + admin + khademA + khademB = 123 active users
                assertThat(s2.lastRowNum - 1).isEqualTo(123)

                for (r in 0..s1.lastRowNum) {
                    val r1 = s1.getRow(r)
                    val r2 = s2.getRow(r)
                    for (c in 0 until r1.lastCellNum) {
                        val v1 = r1.getCell(c)?.toString().orEmpty()
                        val v2 = r2.getCell(c)?.toString().orEmpty()
                        assertThat(v2).isEqualTo(v1)
                    }
                }
            }
        }
    }

    private fun exportToBytes(
        callerId: UUID,
        request: AttendanceExportRequest,
        chunkSize: Int = AttendanceExcelExportService.PAGE_CHUNK_SIZE
    ): ByteArray {
        val prepared = exportService.prepareExport(callerId, request)
        val out = ByteArrayOutputStream()
        exportService.writeExport(prepared, out, chunkSize)
        return out.toByteArray()
    }

    private fun setAuth(userId: UUID, role: UserRole) {
        SecurityContextHolder.getContext().authentication = UsernamePasswordAuthenticationToken(
            userId,
            null,
            listOf(SimpleGrantedAuthority("ROLE_${role.name}"))
        )
    }

    private fun seedRealisticDataset() {
        transactionTemplate.executeWithoutResult {
            stage1 = stageRepository.save(EducationalStage(nameAr = "المرحلة الابتدائية", nameEn = "Primary"))
            stage2 = stageRepository.save(EducationalStage(nameAr = "المرحلة الإعدادية", nameEn = "Preparatory"))
            stage3 = stageRepository.save(EducationalStage(nameAr = "المرحلة الثانوية", nameEn = "Secondary"))

            years = listOf(
                yearRepository.save(EducationalYear(nameAr = "أولى ابتدائي", nameEn = "Primary 1", whatsAppLink = null, stage = stage1)),
                yearRepository.save(EducationalYear(nameAr = "ثانية ابتدائي", nameEn = "Primary 2", whatsAppLink = null, stage = stage1)),
                yearRepository.save(EducationalYear(nameAr = "أولى إعدادي", nameEn = "Prep 1", whatsAppLink = null, stage = stage2)),
                yearRepository.save(EducationalYear(nameAr = "ثانية إعدادي", nameEn = "Prep 2", whatsAppLink = null, stage = stage2)),
                yearRepository.save(EducationalYear(nameAr = "أولى ثانوي", nameEn = "Sec 1", whatsAppLink = null, stage = stage3)),
                yearRepository.save(EducationalYear(nameAr = "ثانية ثانوي", nameEn = "Sec 2", whatsAppLink = null, stage = stage3))
            )

            admin = createUser(0, "Admin", UserRole.ADMIN, UserStatus.APPROVED, false, stage3, years[4])
            khademA = createUser(1, "KhademA", UserRole.KHADEM, UserStatus.APPROVED, false, stage1, years[0])
            khademB = createUser(2, "KhademB", UserRole.KHADEM, UserStatus.APPROVED, false, stage2, years[2])

            val seeded = mutableListOf<User>()
            for (i in 1..120) {
                val year = years[(i - 1) % years.size]
                val role = if (i % 5 == 0) UserRole.KHADEM else UserRole.MAKHDOOM
                seeded.add(createUser(10 + i, "Member$i", role, UserStatus.APPROVED, false, year.stage, year))
            }
            activeUsers = seeded

            for (i in 1..5) {
                createUser(500 + i, "Deleted$i", UserRole.MAKHDOOM, UserStatus.APPROVED, true, stage1, years[0])
                createUser(600 + i, "Pending$i", UserRole.MAKHDOOM, UserStatus.PENDING_APPROVAL, false, stage1, years[0])
            }

            service1 = churchServiceRepository.save(
                ChurchService(
                    name = "اجتماع ابتدائي",
                    createdById = admin.id,
                    responsibleServantIds = mutableSetOf(khademA.id)
                )
            )
            service2 = churchServiceRepository.save(
                ChurchService(
                    name = "اجتماع إعدادي",
                    createdById = admin.id,
                    responsibleServantIds = mutableSetOf(khademB.id)
                )
            )
            service3 = churchServiceRepository.save(
                ChurchService(
                    name = "مدرسة الشمامسة",
                    createdById = admin.id,
                    responsibleServantIds = mutableSetOf()
                )
            )

            service1Events = listOf(
                saveEvent(service1.id, "أسبوع 1", LocalDate.of(2026, 10, 1)),
                saveEvent(service1.id, "أسبوع 2", LocalDate.of(2026, 10, 6)),
                saveEvent(service1.id, "أسبوع 3", LocalDate.of(2026, 10, 12)),
                saveEvent(service1.id, "أسبوع 4", LocalDate.of(2026, 10, 20))
            )
            service2Events = listOf(
                saveEvent(service2.id, "إعدادي 1", LocalDate.of(2026, 10, 2)),
                saveEvent(service2.id, "إعدادي 2", LocalDate.of(2026, 10, 9)),
                saveEvent(service2.id, "إعدادي 3", LocalDate.of(2026, 10, 16)),
                saveEvent(service2.id, "إعدادي 4", LocalDate.of(2026, 10, 23))
            )
            service3Events = listOf(
                saveEvent(service3.id, "شمامسة 1", LocalDate.of(2026, 10, 3)),
                saveEvent(service3.id, "شمامسة 2", LocalDate.of(2026, 10, 10)),
                saveEvent(service3.id, "شمامسة 3", LocalDate.of(2026, 10, 17)),
                saveEvent(service3.id, "شمامسة 4", LocalDate.of(2026, 10, 24))
            )

            val attendees = mutableListOf<EventAttendee>()
            activeUsers.forEachIndexed { idx, user ->
                // Every 4th user has 0 attendance (absentees); others attend subsets across services
                if (idx % 4 != 0) {
                    service1Events.forEachIndexed { eIdx, event ->
                        if ((idx + eIdx) % 2 == 0) {
                            attendees.add(EventAttendee(eventId = event.id, userId = user.id))
                        }
                    }
                    if (idx % 3 == 0) {
                        attendees.add(EventAttendee(eventId = service2Events[0].id, userId = user.id))
                    }
                    if (idx % 5 == 0) {
                        attendees.add(EventAttendee(eventId = service3Events[0].id, userId = user.id))
                    }
                }
            }
            eventAttendeeRepository.saveAll(attendees)
            entityManager.flush()
        }
    }

    private fun saveEvent(serviceId: Long, name: String, date: LocalDate): ServiceEvent {
        return serviceEventRepository.save(
            ServiceEvent(
                serviceId = serviceId,
                name = name,
                eventDate = date,
                startTime = LocalTime.of(10, 0),
                endTime = LocalTime.of(12, 0),
                createdById = admin.id
            )
        )
    }

    private fun createUser(
        seq: Int,
        firstName: String,
        role: UserRole,
        status: UserStatus,
        deleted: Boolean,
        stage: EducationalStage,
        year: EducationalYear
    ): User {
        val codeStr = "U${seq.toString().padStart(8, '0')}"
        val user = User(
            firstName = firstName,
            secondName = "Father",
            thirdName = "Grand",
            lastName = "Family",
            displayName = "$firstName Family",
            nationalId = "30000000${seq.toString().padStart(6, '0')}",
            phone = "+2011${seq.toString().padStart(8, '0')}",
            email = "u$seq@export-test.com",
            passwordHash = "hash",
            gender = Gender.MALE,
            birthDate = LocalDate.of(2008, 1, 1),
            role = role,
            status = status,
            code = codeStr,
            deleted = deleted,
            buildingNo = "1",
            street = "Main",
            area = "Area",
            floor = "1",
            specialMark = "Church"
        )
        val saved = userRepository.save(user)
        when (role) {
            UserRole.KHADEM -> entityManager.persist(
                KhademProfile(
                    user = saved,
                    educationalStage = stage,
                    educationalYear = year
                )
            )
            UserRole.MAKHDOOM -> entityManager.persist(
                MakhdoomProfile(
                    user = saved,
                    shamamsaStudyStatus = ShamamsaStudyStatus.NO,
                    educationalStage = stage,
                    educationalYear = year
                )
            )
            else -> Unit
        }
        return saved
    }

    private fun cleanAll() {
        transactionTemplate.executeWithoutResult {
            entityManager.createNativeQuery("DELETE FROM identity.event_attendees").executeUpdate()
            entityManager.createNativeQuery("DELETE FROM identity.service_events").executeUpdate()
            entityManager.createNativeQuery("DELETE FROM identity.church_service_responsible_servants").executeUpdate()
            entityManager.createNativeQuery("DELETE FROM identity.church_service_educational_stages").executeUpdate()
            entityManager.createNativeQuery("DELETE FROM identity.church_services").executeUpdate()
            entityManager.createNativeQuery("DELETE FROM identity.khadem_profiles").executeUpdate()
            entityManager.createNativeQuery("DELETE FROM identity.makhdoom_profiles").executeUpdate()
            entityManager.createNativeQuery("DELETE FROM identity.users").executeUpdate()
            entityManager.createNativeQuery("DELETE FROM identity.educational_years").executeUpdate()
            entityManager.createNativeQuery("DELETE FROM identity.educational_stages").executeUpdate()
        }
    }
}
