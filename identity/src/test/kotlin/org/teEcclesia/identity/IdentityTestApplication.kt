package org.teEcclesia.identity

import io.mockk.mockk
import org.teEcclesia.events.publisher.TeEcclesiaEventPublisher
import org.teEcclesia.identity.repository.AccountDeletionRequestRepository
import org.teEcclesia.identity.repository.EmailVerificationRepository
import org.teEcclesia.identity.repository.RefreshTokenRepository
import org.teEcclesia.identity.repository.UserRepository
import org.teEcclesia.identity.security.JwtUtil
import org.teEcclesia.identity.service.AuthService
import org.teEcclesia.identity.service.EmailService
import org.teEcclesia.identity.service.UserService
import org.teEcclesia.identity.service.LookupService
import org.teEcclesia.identity.service.ManageLookupService
import org.teEcclesia.identity.api.controller.SystemSettingController
import com.fasterxml.jackson.databind.ObjectMapper
import org.teEcclesia.storage.service.ImageStorageService
import org.teEcclesia.client.ApiClient
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.SpringBootConfiguration
import org.springframework.boot.autoconfigure.EnableAutoConfiguration
import org.springframework.boot.persistence.autoconfigure.EntityScan
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.annotation.Bean
import org.springframework.data.jpa.repository.config.EnableJpaRepositories
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.security.crypto.password.PasswordEncoder
import org.teEcclesia.identity.repository.AreaRepository
import org.teEcclesia.identity.repository.EducationalStageRepository
import org.teEcclesia.identity.repository.EducationalYearRepository
import org.teEcclesia.identity.repository.RankRepository
import org.teEcclesia.identity.repository.SystemSettingRepository
import org.teEcclesia.identity.repository.DeaconsSchoolLevelRepository
import org.teEcclesia.identity.repository.DeaconsSchoolYearRepository
import org.teEcclesia.identity.repository.DeaconsSchoolRecordRepository
import org.teEcclesia.identity.service.ParentProfileService
import org.teEcclesia.identity.service.SystemSettingService
import org.teEcclesia.identity.service.UserCodeGenerator
import org.teEcclesia.identity.service.UserValidationHelper
import org.teEcclesia.identity.api.controller.InternalAuthController
import org.springframework.transaction.PlatformTransactionManager
import org.teEcclesia.identity.attendance.api.AttendanceController
import org.teEcclesia.identity.attendance.repository.ChurchServiceRepository
import org.teEcclesia.identity.attendance.repository.EventAttendeeRepository
import org.teEcclesia.identity.attendance.repository.RepeatedEventRepository
import org.teEcclesia.identity.attendance.repository.ServiceEventRepository
import org.teEcclesia.identity.attendance.service.AttendanceExcelExportService
import org.teEcclesia.identity.attendance.service.AttendanceService
import org.teEcclesia.identity.repository.ParentProfileRepository
import org.teEcclesia.identity.repository.ScheduledNotificationRepository
import org.teEcclesia.identity.repository.WhatsAppPendingTokenRepository
import org.teEcclesia.identity.service.AdminNotificationService
import org.teEcclesia.identity.service.RecurrenceCalculator
import org.teEcclesia.identity.service.ScheduledNotificationService

@SpringBootConfiguration
@EnableAutoConfiguration
@EnableMethodSecurity
@EntityScan(basePackages = ["org.teEcclesia.identity.entity", "org.teEcclesia.identity.attendance.entity"])
@EnableJpaRepositories(basePackages = ["org.teEcclesia.identity.repository", "org.teEcclesia.identity.attendance.repository"])
class IdentityTestApplication {

    @Bean
    fun systemSettingService(systemSettingRepository: SystemSettingRepository): SystemSettingService {
        return SystemSettingService(systemSettingRepository)
    }

    @Bean
    fun passwordEncoder(): PasswordEncoder = BCryptPasswordEncoder()

    @Bean
    fun userCodeGenerator(): UserCodeGenerator = mockk(relaxed = true)

    @Bean
    fun jwtUtil(): JwtUtil = mockk(relaxed = true)

    @Bean
    fun emailService(): EmailService = mockk(relaxed = true)

    @Bean
    fun teEcclesiaEventPublisher(): TeEcclesiaEventPublisher = mockk(relaxed = true)

    @Bean
    fun imageStorageService(): ImageStorageService = mockk(relaxed = true)

    @Bean
    fun apiClient(): ApiClient = mockk(relaxed = true)

    @Bean
    fun objectMapper(): ObjectMapper {
        return ObjectMapper()
    }

    @Bean
    fun userValidationHelper(userRepository: UserRepository): UserValidationHelper {
        return UserValidationHelper(userRepository)
    }

    @Bean
    fun authService(
        userRepository: UserRepository,
        refreshTokenRepository: RefreshTokenRepository,
        emailVerificationRepository: EmailVerificationRepository,
        whatsAppPendingTokenRepository: WhatsAppPendingTokenRepository,
        emailService: EmailService,
        passwordEncoder: PasswordEncoder,
        jwtUtil: JwtUtil,
        teEcclesiaEventPublisher: TeEcclesiaEventPublisher,
        @Value("\${whatsapp.business-phone}") whatsappBusinessPhone: String,
        rankRepository: RankRepository,
        educationalStageRepository: EducationalStageRepository,
        educationalYearRepository: EducationalYearRepository,
        areaRepository: AreaRepository,
        userValidationHelper: UserValidationHelper,
        accountDeletionRequestRepository: AccountDeletionRequestRepository
    ): AuthService {
        return AuthService(
            userRepository = userRepository,
            refreshTokenRepository = refreshTokenRepository,
            otpRepository = emailVerificationRepository,
            whatsAppPendingTokenRepository = whatsAppPendingTokenRepository,
            emailService = emailService,
            passwordEncoder = passwordEncoder,
            jwtUtil = jwtUtil,
            teEcclesiaEventPublisher = teEcclesiaEventPublisher,
            whatsappBusinessPhone = whatsappBusinessPhone,
            rankRepository = rankRepository,
            educationalStageRepository = educationalStageRepository,
            educationalYearRepository = educationalYearRepository,
            areaRepository = areaRepository,
            parentProfileService = parentProfileService(),
            imageStorageService = imageStorageService(),
            userValidationHelper = userValidationHelper,
            accountDeletionRequestRepository = accountDeletionRequestRepository,
            profileImageDirectory = "test-profiles",
            documentsDirectory = "test-docs"
        )
    }

    @Bean
    fun internalAuthController(authService: AuthService): InternalAuthController {
        return InternalAuthController(authService)
    }

    @Bean
    fun systemSettingController(
        systemSettingService: SystemSettingService
    ): SystemSettingController {
        return SystemSettingController(systemSettingService)
    }

    @Bean
    fun parentProfileService(): ParentProfileService {
        return mockk<ParentProfileService>(relaxed = true)
    }

    @Bean
    fun userService(
        userRepository: UserRepository,
        imageStorageService: ImageStorageService,
        teEcclesiaEventPublisher: TeEcclesiaEventPublisher,
        @Value("\${identity.resources.profile-image-directory}") profileImageDirectory: String,
        userCodeGenerator: UserCodeGenerator,
        passwordEncoder: PasswordEncoder,
        educationalStageRepository: EducationalStageRepository,
        educationalYearRepository: EducationalYearRepository,
        rankRepository: RankRepository,
        @Value("\${cdn.endpoint:}") cdnEndpoint: String,
        authService: AuthService,
        userValidationHelper: UserValidationHelper,
        systemSettingService: SystemSettingService,
        deaconsSchoolRecordRepository: DeaconsSchoolRecordRepository,
        deaconsSchoolLevelRepository: DeaconsSchoolLevelRepository = mockk(relaxed = true),
        deaconsSchoolYearRepository: DeaconsSchoolYearRepository = mockk(relaxed = true)
    ): UserService {
        return UserService(
            userRepository = userRepository,
            imageStorageService = imageStorageService,
            eventPublisher = teEcclesiaEventPublisher,
            profileImageDirectory = profileImageDirectory,
            userCodeGenerator = userCodeGenerator,
            passwordEncoder = passwordEncoder,
            educationalStageRepository = educationalStageRepository,
            educationalYearRepository = educationalYearRepository,
            areaRepository = mockk(relaxed = true),
            rankRepository = rankRepository,
            cdnEndpoint = cdnEndpoint,
            parentProfileService = parentProfileService(),
            documentsDirectory = "test-docs",
            authService = authService,
            userValidationHelper = userValidationHelper,
            systemSettingService = systemSettingService,
            deaconsSchoolRecordRepository = deaconsSchoolRecordRepository,
            deaconsSchoolLevelRepository = deaconsSchoolLevelRepository,
            deaconsSchoolYearRepository = deaconsSchoolYearRepository
        )
    }

    @Bean
    fun lookupService(
        rankRepository: RankRepository,
        educationalStageRepository: EducationalStageRepository,
        educationalYearRepository: EducationalYearRepository,
        areaRepository: AreaRepository,
        userRepository: UserRepository,
        deaconsSchoolLevelRepository: DeaconsSchoolLevelRepository = mockk(relaxed = true),
        deaconsSchoolYearRepository: DeaconsSchoolYearRepository = mockk(relaxed = true)
    ): LookupService {
        return LookupService(
            rankRepository = rankRepository,
            educationalStageRepository = educationalStageRepository,
            educationalYearRepository = educationalYearRepository,
            areaRepository = areaRepository,
            userRepository = userRepository,
            deaconsSchoolLevelRepository = deaconsSchoolLevelRepository,
            deaconsSchoolYearRepository = deaconsSchoolYearRepository
        )
    }

    @Bean
    fun manageLookupService(
        areaRepository: AreaRepository,
        deaconsSchoolLevelRepository: DeaconsSchoolLevelRepository,
        deaconsSchoolYearRepository: DeaconsSchoolYearRepository,
        userRepository: UserRepository
    ): ManageLookupService {
        return ManageLookupService(
            areaRepository = areaRepository,
            deaconsSchoolLevelRepository = deaconsSchoolLevelRepository,
            deaconsSchoolYearRepository = deaconsSchoolYearRepository,
            userRepository = userRepository
        )
    }

    @Bean
    fun attendanceService(
        churchServiceRepository: ChurchServiceRepository,
        serviceEventRepository: ServiceEventRepository,
        eventAttendeeRepository: EventAttendeeRepository,
        userRepository: UserRepository,
        educationalStageRepository: EducationalStageRepository,
        repeatedEventRepository: RepeatedEventRepository,
        parentProfileRepository: ParentProfileRepository,
        platformTransactionManager: PlatformTransactionManager
    ): AttendanceService {
        return AttendanceService(
            churchServiceRepository = churchServiceRepository,
            serviceEventRepository = serviceEventRepository,
            eventAttendeeRepository = eventAttendeeRepository,
            userRepository = userRepository,
            educationalStageRepository = educationalStageRepository,
            repeatedEventRepository = repeatedEventRepository,
            parentProfileRepository = parentProfileRepository,
            platformTransactionManager = platformTransactionManager,
            cdnEndpoint = "https://cdn.test",
            profileImageDirectory = "profile"
        )
    }

    @Bean
    fun adminNotificationService(
        userRepository: UserRepository,
        teEcclesiaEventPublisher: TeEcclesiaEventPublisher
    ): AdminNotificationService {
        return AdminNotificationService(
            userRepository = userRepository,
            eventPublisher = teEcclesiaEventPublisher
        )
    }

    @Bean
    fun recurrenceCalculator(): RecurrenceCalculator = RecurrenceCalculator()

    @Bean
    fun scheduledNotificationService(
        scheduledNotificationRepository: ScheduledNotificationRepository,
        educationalStageRepository: EducationalStageRepository,
        adminNotificationService: AdminNotificationService,
        recurrenceCalculator: RecurrenceCalculator,
        applicationEventPublisher: ApplicationEventPublisher,
        platformTransactionManager: PlatformTransactionManager
    ): ScheduledNotificationService {
        return ScheduledNotificationService(
            scheduledNotificationRepository = scheduledNotificationRepository,
            educationalStageRepository = educationalStageRepository,
            adminNotificationService = adminNotificationService,
            recurrenceCalculator = recurrenceCalculator,
            applicationEventPublisher = applicationEventPublisher,
            platformTransactionManager = platformTransactionManager,
            cdnEndpoint = "https://cdn.test",
            profileImageDirectory = "profile"
        )
    }

    @Bean
    fun attendanceExcelExportService(
        churchServiceRepository: ChurchServiceRepository,
        serviceEventRepository: ServiceEventRepository,
        eventAttendeeRepository: EventAttendeeRepository,
        userRepository: UserRepository
    ): AttendanceExcelExportService {
        return AttendanceExcelExportService(
            churchServiceRepository = churchServiceRepository,
            serviceEventRepository = serviceEventRepository,
            eventAttendeeRepository = eventAttendeeRepository,
            userRepository = userRepository
        )
    }

    @Bean
    fun attendanceController(
        attendanceService: AttendanceService,
        attendanceExcelExportService: AttendanceExcelExportService
    ): AttendanceController {
        return AttendanceController(
            attendanceService = attendanceService,
            attendanceExcelExportService = attendanceExcelExportService
        )
    }
}

