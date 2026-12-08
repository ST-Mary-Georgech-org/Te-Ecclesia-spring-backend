package org.teEcclesia.identity.integration

import com.google.common.truth.Truth.assertThat
import jakarta.persistence.EntityManagerFactory
import org.hibernate.SessionFactory
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.data.domain.PageRequest
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.TestPropertySource
import org.teEcclesia.identity.IdentityTestApplication
import org.teEcclesia.identity.api.dto.request.ScheduledNotificationRequest
import org.teEcclesia.identity.attendance.entity.ChurchService
import org.teEcclesia.identity.attendance.entity.ServiceEvent
import org.teEcclesia.identity.attendance.repository.ChurchServiceRepository
import org.teEcclesia.identity.attendance.repository.ServiceEventRepository
import org.teEcclesia.identity.attendance.service.AttendanceService
import org.teEcclesia.identity.entity.User
import org.teEcclesia.identity.entity.enums.Gender
import org.teEcclesia.identity.entity.enums.NotificationRecurrenceType
import org.teEcclesia.identity.entity.enums.UserRole
import org.teEcclesia.identity.entity.enums.UserStatus
import org.teEcclesia.identity.repository.ScheduledNotificationRepository
import org.teEcclesia.identity.repository.UserRepository
import org.teEcclesia.identity.service.ScheduledNotificationService
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

@SpringBootTest(classes = [IdentityTestApplication::class])
@ActiveProfiles("test")
@TestPropertySource(
    properties = [
        "spring.datasource.url=jdbc:h2:mem:identity_events_sched_int_test;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect"
    ]
)
class AttendanceEventSearchAndScheduledNotificationsIntegrationTest {

    @Autowired private lateinit var attendanceService: AttendanceService
    @Autowired private lateinit var scheduledNotificationService: ScheduledNotificationService
    @Autowired private lateinit var entityManagerFactory: EntityManagerFactory

    @Autowired private lateinit var userRepository: UserRepository
    @Autowired private lateinit var churchServiceRepository: ChurchServiceRepository
    @Autowired private lateinit var serviceEventRepository: ServiceEventRepository
    @Autowired private lateinit var scheduledNotificationRepository: ScheduledNotificationRepository

    private lateinit var admin: User
    private lateinit var member: User

    @BeforeEach
    fun setUp() {
        cleanAll()
        admin = userRepository.save(
            User(
                firstName = "Admin",
                secondName = "One",
                thirdName = "Two",
                lastName = "Three",
                displayName = "Admin One",
                nationalId = "20000000000001",
                phone = "+201200000001",
                email = "admin.sched@test.com",
                passwordHash = "hash",
                gender = Gender.MALE,
                birthDate = LocalDate.of(1995, 1, 1),
                role = UserRole.ADMIN,
                status = UserStatus.APPROVED,
                buildingNo = "1",
                street = "Main",
                area = "Area",
                floor = "1",
                specialMark = "Near Church"
            )
        )
        member = userRepository.save(
            User(
                firstName = "Mina",
                secondName = "George",
                thirdName = "Adel",
                lastName = "Nabil",
                displayName = "Mina George",
                nationalId = "20000000000002",
                phone = "+201200000002",
                email = "mina.sched@test.com",
                passwordHash = "hash",
                gender = Gender.MALE,
                birthDate = LocalDate.of(2004, 5, 1),
                role = UserRole.MAKHDOOM,
                status = UserStatus.APPROVED,
                buildingNo = "2",
                street = "Main",
                area = "Area",
                floor = "2",
                specialMark = "Near School"
            )
        )
    }

    @AfterEach
    fun tearDown() {
        cleanAll()
    }

    @Test
    fun `searchEvents should support null query service filter date range and exclude deleted services`() {
        val service1 = churchServiceRepository.save(ChurchService(name = "تسبحة", createdById = admin.id))
        val service2 = churchServiceRepository.save(ChurchService(name = "ألحان", createdById = admin.id))
        val deletedService = churchServiceRepository.save(
            ChurchService(name = "محذوفة", createdById = admin.id, deleted = true)
        )

        val e1 = serviceEventRepository.save(
            ServiceEvent(
                serviceId = service1.id,
                name = "تسبحة الجمعة",
                eventDate = LocalDate.of(2026, 12, 1),
                startTime = LocalTime.of(19, 0),
                endTime = LocalTime.of(21, 0),
                createdById = admin.id
            )
        )
        val e2 = serviceEventRepository.save(
            ServiceEvent(
                serviceId = service2.id,
                name = "مراجعة ألحان",
                eventDate = LocalDate.of(2026, 12, 10),
                startTime = LocalTime.of(18, 0),
                endTime = LocalTime.of(20, 0),
                createdById = admin.id
            )
        )
        serviceEventRepository.save(
            ServiceEvent(
                serviceId = deletedService.id,
                name = "حدث محذوف",
                eventDate = LocalDate.of(2026, 12, 5),
                startTime = LocalTime.of(10, 0),
                endTime = LocalTime.of(12, 0),
                createdById = admin.id
            )
        )

        val allEvents = attendanceService.searchEvents(null, null, null, null, PageRequest.of(0, 15))
        assertThat(allEvents.content.map { it.id }).containsExactly(e2.id, e1.id).inOrder()
        assertThat(allEvents.content.map { it.serviceName }).containsExactly("ألحان", "تسبحة").inOrder()

        val byQuery = attendanceService.searchEvents("تسبحة", null, null, null, PageRequest.of(0, 15))
        assertThat(byQuery.content.map { it.id }).containsExactly(e1.id)

        val byServiceAndDate = attendanceService.searchEvents(
            query = null,
            serviceId = service2.id,
            fromDate = LocalDate.of(2026, 12, 5),
            toDate = LocalDate.of(2026, 12, 15),
            pageable = PageRequest.of(0, 15)
        )
        assertThat(byServiceAndDate.content.map { it.id }).containsExactly(e2.id)

        val onlyFromDate = attendanceService.searchEvents(null, null, LocalDate.of(2026, 12, 5), null, PageRequest.of(0, 15))
        assertThat(onlyFromDate.content.map { it.id }).containsExactly(e2.id)

        val onlyToDate = attendanceService.searchEvents(null, null, null, LocalDate.of(2026, 12, 5), PageRequest.of(0, 15))
        assertThat(onlyToDate.content.map { it.id }).containsExactly(e1.id)

        val onlyService = attendanceService.searchEvents(null, service1.id, null, null, PageRequest.of(0, 15))
        assertThat(onlyService.content.map { it.id }).containsExactly(e1.id)

        val invertedDates = attendanceService.searchEvents(
            null,
            null,
            LocalDate.of(2026, 12, 20),
            LocalDate.of(2026, 12, 1),
            PageRequest.of(0, 15)
        )
        assertThat(invertedDates.content).isEmpty()

        val unnamedEvent = serviceEventRepository.save(
            ServiceEvent(
                serviceId = service1.id,
                name = null,
                eventDate = LocalDate.of(2026, 12, 2),
                startTime = LocalTime.of(10, 0),
                endTime = LocalTime.of(11, 0),
                createdById = admin.id
            )
        )
        val matchedByServiceName = attendanceService.searchEvents("تسبحة", null, null, null, PageRequest.of(0, 15))
        assertThat(matchedByServiceName.content.map { it.id }).containsExactly(unnamedEvent.id, e1.id).inOrder()
    }

    @Test
    fun `scheduledNotification CRUD toggle and due processing should work without loading User profiles`() {
        val created = scheduledNotificationService.create(
            admin.id,
            ScheduledNotificationRequest(
                name = "تذكير القداس الأسبوعي",
                title = "القداس غداً",
                body = "ننتظركم الساعة 8 صباحاً",
                userIds = listOf(member.id),
                role = null,
                educationalStageId = null,
                dataPayload = mapOf("screen" to "home"),
                recurrenceType = NotificationRecurrenceType.WEEKLY,
                intervalValue = 1,
                sendTime = LocalTime.of(20, 0),
                daysOfWeek = listOf(DayOfWeek.SATURDAY, DayOfWeek.WEDNESDAY),
                daysOfMonth = emptyList(),
                startDate = null,
                endDate = null,
                active = true
            )
        )

        assertThat(created.id).isGreaterThan(0L)
        assertThat(created.nextRunAt).isNotNull()
        assertThat(created.targetUsers).hasSize(1)
        assertThat(created.targetUsers[0].id).isEqualTo(member.id.toString())

        val stats = entityManagerFactory.unwrap(SessionFactory::class.java).statistics
        stats.isStatisticsEnabled = true
        stats.clear()

        val fetched = scheduledNotificationService.getById(created.id)
        assertThat(fetched.name).isEqualTo("تذكير القداس الأسبوعي")
        assertThat(fetched.targetUsers).hasSize(1)
        assertThat(stats.getEntityStatistics("org.teEcclesia.identity.entity.KahenProfile").loadCount).isEqualTo(0L)
        assertThat(stats.getEntityStatistics("org.teEcclesia.identity.entity.OrdinationProfile").loadCount).isEqualTo(0L)
        assertThat(stats.getEntityStatistics("org.teEcclesia.identity.entity.ParentProfile").loadCount).isEqualTo(0L)

        val listPage = scheduledNotificationService.list(PageRequest.of(0, 20))
        assertThat(listPage.content).hasSize(1)
        assertThat(listPage.content[0].targetUserCount).isEqualTo(1)

        val paused = scheduledNotificationService.toggleActive(created.id, false)
        assertThat(paused.active).isFalse()
        assertThat(paused.nextRunAt).isNull()

        val resumed = scheduledNotificationService.toggleActive(created.id, true)
        assertThat(resumed.active).isTrue()
        assertThat(resumed.nextRunAt).isNotNull()

        val entity = scheduledNotificationRepository.findById(created.id).orElseThrow()
        scheduledNotificationRepository.save(entity.copy(nextRunAt = Instant.now().minusSeconds(60)))

        scheduledNotificationService.processDueNotifications()

        val afterDispatch = scheduledNotificationService.getById(created.id)
        assertThat(afterDispatch.lastSentAt).isNotNull()
        assertThat(afterDispatch.nextRunAt).isNotNull()
        assertThat(afterDispatch.nextRunAt!!.isAfter(Instant.now().minusSeconds(5))).isTrue()

        scheduledNotificationService.delete(created.id)
        assertThat(scheduledNotificationService.list(PageRequest.of(0, 20)).content).isEmpty()
    }

    @Test
    fun `scheduledNotification should validate edge cases and handle inactive and mode updates`() {
        val baseRequest = ScheduledNotificationRequest(
            name = "اختبار",
            title = "عنوان",
            body = "محتوى",
            userIds = null,
            role = UserRole.MAKHDOOM,
            educationalStageId = null,
            dataPayload = null,
            recurrenceType = NotificationRecurrenceType.HOURLY,
            intervalValue = 2,
            sendTime = LocalTime.of(9, 0),
            daysOfWeek = emptyList(),
            daysOfMonth = emptyList(),
            startDate = null,
            endDate = null,
            active = false
        )

        val inactive = scheduledNotificationService.create(admin.id, baseRequest)
        assertThat(inactive.active).isFalse()
        assertThat(inactive.nextRunAt).isNull()
        scheduledNotificationService.processDueNotifications()
        assertThat(scheduledNotificationService.getById(inactive.id).lastSentAt).isNull()

        val updatedToMonthly = scheduledNotificationService.update(
            inactive.id,
            baseRequest.copy(
                recurrenceType = NotificationRecurrenceType.MONTHLY,
                daysOfMonth = listOf(1, 31),
                active = true
            )
        )
        assertThat(updatedToMonthly.recurrenceType).isEqualTo(NotificationRecurrenceType.MONTHLY)
        assertThat(updatedToMonthly.daysOfMonth).containsExactly(1, 31)
        assertThat(updatedToMonthly.nextRunAt).isNotNull()

        assertThrows<IllegalArgumentException> {
            scheduledNotificationService.create(admin.id, baseRequest.copy(intervalValue = 0, active = true))
        }
        assertThrows<IllegalArgumentException> {
            scheduledNotificationService.create(
                admin.id,
                baseRequest.copy(recurrenceType = NotificationRecurrenceType.WEEKLY, daysOfWeek = emptyList(), active = true)
            )
        }
        assertThrows<IllegalArgumentException> {
            scheduledNotificationService.create(
                admin.id,
                baseRequest.copy(recurrenceType = NotificationRecurrenceType.MONTHLY, daysOfMonth = listOf(32), active = true)
            )
        }
        assertThrows<IllegalArgumentException> {
            scheduledNotificationService.create(
                admin.id,
                baseRequest.copy(
                    startDate = LocalDate.of(2027, 6, 10),
                    endDate = LocalDate.of(2027, 6, 1),
                    active = true
                )
            )
        }
        assertThrows<IllegalArgumentException> {
            scheduledNotificationService.create(
                admin.id,
                baseRequest.copy(
                    startDate = LocalDate.of(2020, 1, 1),
                    endDate = LocalDate.of(2020, 1, 2),
                    active = true
                )
            )
        }
    }

    private fun cleanAll() {
        scheduledNotificationRepository.deleteAll()
        serviceEventRepository.deleteAll()
        churchServiceRepository.deleteAll()
        userRepository.deleteAll()
    }
}
