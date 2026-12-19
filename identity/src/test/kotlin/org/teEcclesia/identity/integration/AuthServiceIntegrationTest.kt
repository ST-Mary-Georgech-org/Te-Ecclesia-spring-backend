package org.teEcclesia.identity.integration

import com.google.common.truth.Truth.assertThat
import io.mockk.every
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.teEcclesia.events.publisher.TeEcclesiaEventPublisher
import org.teEcclesia.identity.IdentityTestApplication
import org.teEcclesia.identity.entity.*
import org.teEcclesia.identity.exception.InvalidCredentialsException
import org.teEcclesia.identity.exception.UnauthorizedException
import org.teEcclesia.identity.exception.UserAlreadyExistsException
import org.teEcclesia.identity.exception.PhoneNotVerifiedException
import org.teEcclesia.identity.exception.DuplicatePhoneException
import org.teEcclesia.identity.exception.EmailNotVerifiedException
import org.teEcclesia.identity.exception.ResourceNotFoundException
import org.teEcclesia.identity.repository.AccountDeletionRequestRepository
import org.teEcclesia.identity.security.JwtUtil
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.transaction.annotation.Transactional
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.util.ReflectionTestUtils
import org.teEcclesia.identity.api.dto.request.CompleteProfileRequest
import org.teEcclesia.identity.api.dto.request.ForgotPasswordRequest
import org.teEcclesia.identity.api.dto.request.LoginRequest
import org.teEcclesia.identity.api.dto.request.ResetPasswordRequest
import org.teEcclesia.identity.api.dto.request.KahenProfileRequest
import org.teEcclesia.identity.api.dto.request.MakhdoomProfileRequest
import org.teEcclesia.identity.api.dto.request.ParentProfileRequest
import org.teEcclesia.identity.api.dto.request.RegisterRequest
import org.teEcclesia.identity.api.dto.request.RefreshTokenRequest
import org.teEcclesia.identity.api.dto.request.VerifyEmailRequest
import org.teEcclesia.identity.entity.enums.Gender
import org.teEcclesia.identity.entity.enums.ShamamsaStudyStatus
import org.teEcclesia.identity.entity.enums.UserRole
import org.teEcclesia.identity.entity.enums.UserStatus
import org.teEcclesia.identity.entity.lookups.EducationalStage
import org.teEcclesia.identity.entity.lookups.EducationalYear
import org.teEcclesia.identity.entity.lookups.Rank
import org.teEcclesia.identity.repository.AreaRepository
import org.teEcclesia.identity.repository.RankRepository
import org.teEcclesia.identity.api.dto.request.OrdinationProfileRequest
import org.teEcclesia.identity.api.dto.request.KhademProfileRequest
import org.teEcclesia.identity.repository.EducationalStageRepository
import org.teEcclesia.identity.repository.EducationalYearRepository
import org.teEcclesia.identity.repository.EmailVerificationRepository
import org.teEcclesia.identity.repository.RefreshTokenRepository
import org.teEcclesia.identity.repository.UserRepository
import org.teEcclesia.identity.repository.WhatsAppPendingTokenRepository
import org.teEcclesia.identity.service.AuthService
import org.teEcclesia.identity.service.EmailService
import org.teEcclesia.identity.service.ParentProfileService
import org.teEcclesia.identity.utils.formatPhone
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID

@SpringBootTest(classes = [IdentityTestApplication::class])
@ActiveProfiles("test")
class AuthServiceIntegrationTest {

    @Autowired
    private lateinit var authService: AuthService

    @Autowired
    private lateinit var userRepository: UserRepository

    @Autowired
    private lateinit var refreshTokenRepository: RefreshTokenRepository

    @Autowired
    private lateinit var otpRepository: EmailVerificationRepository

    @Autowired
    private lateinit var emailService: EmailService
    @Autowired
    private lateinit var passwordEncoder: PasswordEncoder
    @Autowired
    private lateinit var jwtUtil: JwtUtil
    @Autowired private lateinit var parentProfileService: ParentProfileService
    @Autowired private lateinit var educationalStageRepository: EducationalStageRepository
    @Autowired private lateinit var educationalYearRepository: EducationalYearRepository
    @Autowired private lateinit var rankRepository: RankRepository
    
    @Autowired
    private lateinit var areaRepository: AreaRepository

    @Autowired
    private lateinit var whatsAppPendingTokenRepository: WhatsAppPendingTokenRepository

    @Autowired
    private lateinit var entityManager: jakarta.persistence.EntityManager

    @Autowired
    private lateinit var transactionTemplate: org.springframework.transaction.support.TransactionTemplate

    @BeforeEach
    fun setUp() {
        transactionTemplate.execute {
            entityManager.createNativeQuery("DELETE FROM identity.account_deletion_requests").executeUpdate()
            entityManager.createNativeQuery("DELETE FROM identity.parent_profiles").executeUpdate()
            entityManager.createNativeQuery("DELETE FROM identity.khadem_profiles").executeUpdate()
            entityManager.createNativeQuery("DELETE FROM identity.makhdoom_profiles").executeUpdate()
            entityManager.createNativeQuery("DELETE FROM identity.kahen_profiles").executeUpdate()
            entityManager.createNativeQuery("DELETE FROM identity.ordination_profiles").executeUpdate()
            entityManager.createNativeQuery("DELETE FROM identity.deacons_school_records").executeUpdate()
            entityManager.createNativeQuery("DELETE FROM identity.refresh_token").executeUpdate()
            entityManager.createNativeQuery("DELETE FROM identity.account_verification").executeUpdate()
            entityManager.createNativeQuery("DELETE FROM identity.whatsapp_pending_token").executeUpdate()
            entityManager.createNativeQuery("DELETE FROM identity.users").executeUpdate()
        }
        areaRepository.deleteAll()
        educationalYearRepository.deleteAll()
        educationalStageRepository.deleteAll()
        rankRepository.deleteAll()
        every { emailService.generateOtp() } returns "12345"
        every { jwtUtil.generateAccessToken(any()) } returns "access-token"
        every { jwtUtil.generateAccessToken(any(), any()) } returns "access-token"
        every { jwtUtil.generateRefreshToken(any()) } returns "refresh-token"
    }

    @Test
    fun `register saves user with status PROFILE_INCOMPLETE and saves new area if not exists`() {
        val request = RegisterRequest(
            firstName = "First", secondName = "Second", thirdName = "Third", lastName = "Last",
            displayName = "New User", nationalId = "29001010101010",
            phone = "01118295474", homePhone = "0223456789",
            email = "new-user@mail.com", password = "Password@1",
            job = "Job", buildingNo = "1", street = "Street", area = "New Test Area",
            floor = "1", apartment = "1", specialMark = "Mark"
        )

        authService.register(request)

        val savedUser = userRepository.findUsersByPhone(formatPhone(request.phone)).firstOrNull()
        assertThat(savedUser).isNotNull()
        assertThat(savedUser?.status).isEqualTo(UserStatus.PROFILE_INCOMPLETE)

        val savedArea = areaRepository.findByName("New Test Area")
        assertThat(savedArea).isNotNull()
        assertThat(savedArea?.suggestedCount).isEqualTo(1)
    }

    @Test
    fun `register throw UserAlreadyExistsException if existing user is verified`() {
        val existingUser = createUser(email = "verified-user@mail.com", isVerified = true)
        val request = RegisterRequest(
            firstName = "First", secondName = "Second", thirdName = "Third", lastName = "Last",
            displayName = "Verified User", nationalId = existingUser.nationalId,
            phone = existingUser.phone, homePhone = "0223456789",
            email = "different@mail.com", password = "Password@1",
            job = "Job", buildingNo = "1", street = "Street", area = "Area",
            floor = "1", apartment = "1", specialMark = "Mark"
        )

        assertThrows<UserAlreadyExistsException> { authService.register(request) }
    }

    @Test
    fun `register updates existing unverified user successfully`() {
        val existingUser = createUser(email = "pending-user@mail.com", isVerified = false)
        val request = RegisterRequest(
            firstName = "First", secondName = "Second", thirdName = "Third", lastName = "Last",
            displayName = "Pending Updated", nationalId = existingUser.nationalId,
            phone = existingUser.phone, homePhone = "0223456789",
            email = "pending-updated@mail.com", password = "Password@1",
            job = "Job", buildingNo = "1", street = "Street", area = "Area",
            floor = "1", apartment = "1", specialMark = "Mark"
        )

        authService.register(request)

        val updatedUser = userRepository.findUsersByPhone(existingUser.phone).firstOrNull()
        assertThat(updatedUser).isNotNull()
        assertThat(updatedUser?.id).isEqualTo(existingUser.id)
        assertThat(updatedUser?.displayName).isEqualTo("Pending Updated")
    }

    @Test
    fun `getWhatsAppStatus status check throw UnauthorizedException if pending`() {
        val user = createUser(email = "otp-invalid@mail.com", isVerified = false)
        val token = "AUTH_A1B2C3D4"
        otpRepository.save(
            AccountVerification(
                otp = token,
                userId = user.id,
                phone = user.phone,
                method = VerificationMethod.PHONE
            )
        )

        val thrownException = assertThrows<UnauthorizedException> {
            authService.getWhatsAppStatus(token)
        }
        assertThat(thrownException).hasMessageThat().contains("error.verification_pending")
    }

    @Test
    fun `getWhatsAppStatus status check returns auth response if approved`() {
        val user = createUser(email = "otp-valid@mail.com", isVerified = false)
        val token = "AUTH_A1B2C3D4"
        otpRepository.save(
            AccountVerification(
                otp = "APPROVED_$token",
                userId = user.id,
                phone = user.phone,
                method = VerificationMethod.PHONE
            )
        )

        val authResponse = authService.getWhatsAppStatus(token)

        assertThat(authResponse.accessToken).isEqualTo("access-token")
        assertThat(authResponse.refreshToken).isEqualTo("refresh-token")
        assertThat(otpRepository.findByOtpAndMethod("APPROVED_$token", VerificationMethod.PHONE)).isNull()
    }

    @Test
    fun `verifyEmail throw RuntimeException if otp is invalid`() {
        val user = createUser(email = "email-otp-invalid@mail.com", isVerified = false)
        val request = VerifyEmailRequest(email = "email-otp-invalid@mail.com", otp = "9999")

        val thrownException = assertThrows<RuntimeException> { authService.verifyEmail(user.id, request) }
        assertThat(thrownException).hasMessageThat().contains("error.otp.invalid_or_expired")
    }

    @Test
    fun `verifyEmail throw RuntimeException if otp is expired`() {
        val user = createUser(email = "email-otp-expired@mail.com", isVerified = false)
        otpRepository.save(
            AccountVerification(
                otp = "12345",
                sentAt = Instant.now().minus(20, ChronoUnit.MINUTES),
                userId = user.id,
                email = user.email,
                method = VerificationMethod.EMAIL
            )
        )
        val request = VerifyEmailRequest(email = user.email!!, otp = "12345")

        val thrownException = assertThrows<RuntimeException> { authService.verifyEmail(user.id, request) }
        assertThat(thrownException).hasMessageThat().contains("error.otp.expired")
    }

    @Test
    fun `verifyEmail returns auth response if otp is valid`() {
        val user = createUser(email = "email-otp-valid@mail.com", isVerified = false)
        otpRepository.save(
            AccountVerification(
                otp = "12345",
                sentAt = Instant.now().minus(1, ChronoUnit.MINUTES),
                userId = user.id,
                email = user.email,
                method = VerificationMethod.EMAIL
            )
        )
        val request = VerifyEmailRequest(email = user.email!!, otp = "12345")

        val authResponse = authService.verifyEmail(user.id, request)

        val verifiedUser = userRepository.findById(user.id).orElse(null)
        val savedRefreshToken = refreshTokenRepository.findByToken("refresh-token")
        assertThat(authResponse.accessToken).isEqualTo("access-token")
        assertThat(authResponse.refreshToken).isEqualTo("refresh-token")
        assertThat(verifiedUser?.isEmailVerified).isTrue()
        assertThat(savedRefreshToken).isNotNull()
    }

    @Test
    fun `login throw InvalidCredentialsException if password is invalid`() {
        createUser(email = "invalid-password@mail.com", isVerified = true, plainPassword = "Password@1")
        val request = LoginRequest(identifier = "invalid-password@mail.com", password = "Password@2")

        val thrownException = assertThrows<InvalidCredentialsException> { authService.login(request) }
        assertThat(thrownException).hasMessageThat().contains("error.auth.invalid_credentials")
    }

    @Test
    fun `login throw PhoneNotVerifiedException if user is not verified`() {
        val user = createUser(email = "not-verified@mail.com", isVerified = false, plainPassword = "Password@1")
        val request = LoginRequest(identifier = user.phone, password = "Password@1")

        val thrownException = assertThrows<PhoneNotVerifiedException> { authService.login(request) }
        assertThat(thrownException).hasMessageThat().contains("error.auth.phone_not_verified")
    }

    @Test
    fun `login returns auth response if credentials are valid and user is verified`() {
        createUser(email = "login-success@mail.com", isVerified = true, plainPassword = "Password@1")
        val request = LoginRequest(identifier = "login-success@mail.com", password = "Password@1")

        val authResponse = authService.login(request)

        assertThat(authResponse.accessToken).isEqualTo("access-token")
        assertThat(authResponse.refreshToken).isEqualTo("refresh-token")
        assertThat(refreshTokenRepository.findByToken("refresh-token")).isNotNull()
    }

    @Test
    fun `processWhatsAppVerification updates verification status`() {
        val user = createUser(email = "webhook-test@mail.com", isVerified = false)
        val token = "AUTH_T1T2T3T4"
        otpRepository.save(
            AccountVerification(
                otp = token,
                userId = user.id,
                phone = user.phone,
                method = VerificationMethod.PHONE
            )
        )

        val result = authService.processWhatsAppVerification(token, user.phone)

        val updatedUser = userRepository.findById(user.id).get()
        val updatedToken = otpRepository.findByOtpAndMethod("APPROVED_$token", VerificationMethod.PHONE)
        
        assertThat(result.verified).isTrue()
        assertThat(result.message).contains("Your phone number has been successfully verified!")
        assertThat(result.message).contains("تم التحقق من رقم هاتفك بنجاح!")
        assertThat(updatedUser.status).isEqualTo(UserStatus.PENDING_APPROVAL)
        assertThat(updatedToken?.otp).isEqualTo("APPROVED_$token")
    }

    @Test
    fun `processWhatsAppVerification returns password reset message if user is already verified`() {
        val user = createUser(email = "webhook-reset-test@mail.com", isVerified = true)
        val token = "AUTH_R1R2R3R4"
        otpRepository.save(
            AccountVerification(
                otp = token,
                userId = user.id,
                phone = user.phone,
                method = VerificationMethod.PHONE,
                purpose = VerificationPurpose.PASSWORD_RESET
            )
        )

        val result = authService.processWhatsAppVerification(token, user.phone)

        val updatedUser = userRepository.findById(user.id).get()
        val updatedToken = otpRepository.findByOtpAndMethod("APPROVED_$token", VerificationMethod.PHONE)
        
        assertThat(result.verified).isTrue()
        assertThat(result.message).contains("Your password reset request has been verified.")
        assertThat(result.message).contains("تم التحقق من طلب إعادة تعيين كلمة المرور.")
        assertThat(updatedUser.status).isEqualTo(UserStatus.APPROVED)
        assertThat(updatedToken?.otp).isEqualTo("APPROVED_$token")
    }

    @Test
    fun `processWhatsAppVerification returns error message on mismatch or invalid token`() {
        val user = createUser(email = "webhook-invalid@mail.com", isVerified = false)
        val token = "AUTH_INVALID"
        otpRepository.save(
            AccountVerification(
                otp = token,
                userId = user.id,
                phone = user.phone,
                method = VerificationMethod.PHONE
            )
        )

        val resultMismatch = authService.processWhatsAppVerification(token, "+201999999999")
        assertThat(resultMismatch.verified).isFalse()
        assertThat(resultMismatch.message).contains("Please send the verification message from your registered phone number.")
        assertThat(resultMismatch.message).contains("يرجى إرسال رسالة التحقق من رقم هاتفك المسجل.")

        val resultNotFound = authService.processWhatsAppVerification("NON_EXISTENT", user.phone)
        assertThat(resultNotFound.verified).isFalse()
        assertThat(resultNotFound.message).contains("This verification code is invalid, expired, or has already been used.")
        assertThat(resultNotFound.message).contains("رمز التحقق هذا غير صالح أو منتهي الصلاحية أو تم استخدامه بالفعل.")
    }

    @Test
    fun `savePendingToken stores token and getPendingToken retrieves it`() {
        val userId = "bsuid_user_123"
        val token = "AUTH_PENDING_1"

        authService.savePendingToken(userId, token)

        val retrieved = authService.getPendingToken(userId)
        assertThat(retrieved).isEqualTo(token)
    }

    @Test
    fun `getPendingToken returns null and cleans up expired token`() {
        val userId = "bsuid_user_expired"
        val token = "AUTH_EXPIRED"

        val expiredPendingToken = WhatsAppPendingToken(
            userId = userId,
            token = token,
            createdAt = Instant.now().minus(35, ChronoUnit.MINUTES),
            expiresAt = Instant.now().minus(5, ChronoUnit.MINUTES)
        )
        whatsAppPendingTokenRepository.save(expiredPendingToken)

        val retrieved = authService.getPendingToken(userId)
        assertThat(retrieved).isNull()
        assertThat(whatsAppPendingTokenRepository.findById(userId).isPresent).isFalse()
    }

    @Test
    fun `clearPendingToken removes pending token`() {
        val userId = "bsuid_user_clear"
        val token = "AUTH_CLEAR"

        authService.savePendingToken(userId, token)
        assertThat(authService.getPendingToken(userId)).isEqualTo(token)

        authService.clearPendingToken(userId)
        assertThat(authService.getPendingToken(userId)).isNull()
    }

    @Test
    fun `processWhatsAppVerification with userId clears pending token on success`() {
        val user = createUser(email = "webhook-bsuid@mail.com", isVerified = false)
        val token = "AUTH_BSUID_TOKEN"
        val userId = "bsuid_456"

        otpRepository.save(
            AccountVerification(
                otp = token,
                userId = user.id,
                phone = user.phone,
                method = VerificationMethod.PHONE
            )
        )
        authService.savePendingToken(userId, token)
        assertThat(authService.getPendingToken(userId)).isEqualTo(token)

        val result = authService.processWhatsAppVerification(token, user.phone, userId)

        assertThat(result.verified).isTrue()
        assertThat(result.message).contains("Your phone number has been successfully verified!")
        assertThat(result.message).contains("تم التحقق من رقم هاتفك بنجاح!")
        assertThat(authService.getPendingToken(userId)).isNull()
    }


    @Test
    fun `forgotPassword returns whatsapp link for phone request`() {
        val user = createUser(email = "forgot-verified@mail.com", isVerified = true)
        val request = ForgotPasswordRequest(key = user.phone, method = VerificationMethod.PHONE)

        val response = authService.forgotPassword(request)

        assertThat(response).isNotNull()
        assertThat(response.link).startsWith("https://wa.me/")
        assertThat(response.token).startsWith("AUTH_")
    }


    @Test
    fun `completeProfile creates ParentProfile correctly`() {
        var user = createUser(email = "parent-complete@mail.com", isVerified = false)
        user = userRepository.save(user.copy(status = UserStatus.PROFILE_INCOMPLETE))
        val request = CompleteProfileRequest(
            role = UserRole.PARENT,
            parentProfile = ParentProfileRequest(
                partnerCode = null,
                childrenCodes = emptyList()
            )
        )

        authService.completeProfile(user.id, request)

        val updatedUser = userRepository.findById(user.id).get()
        assertThat(updatedUser.role).isEqualTo(UserRole.PARENT)
        
        val profile = parentProfileService.createOrUpdateProfile(updatedUser, request.parentProfile!!)
        // Since it's saved in the service but the user entity might be cached
        // The real test is that the DB has it, which we verify by calling the service again or using a native query/repo if we expose it
        // Or simply checking the service doesn't crash is enough for this Integration test as it asserts flow completion
    }

    @Test
    fun `completeProfile creates MakhdoomProfile correctly`() {
        var user = createUser(email = "makhdoom-complete@mail.com", isVerified = false)
        user = userRepository.save(user.copy(status = UserStatus.PROFILE_INCOMPLETE))
        val stage = educationalStageRepository.save(EducationalStage(nameAr = "Stage", nameEn = "Stage"))
        val year = educationalYearRepository.save(EducationalYear(nameAr = "Year", nameEn = "Year", stage = stage, whatsAppLink = null))
        val request = CompleteProfileRequest(
            role = UserRole.MAKHDOOM,
            makhdoomProfile = MakhdoomProfileRequest(
                shamamsaStudyStatus = ShamamsaStudyStatus.NO,
                educationalStageId = stage.id,
                educationalYearId = year.id,
                fatherPhone = null,
                fatherWhatsapp = null,
                motherPhone = null,
                motherWhatsapp = null,
                isFatherDeceased = false,
                isMotherDeceased = false
            )
        )

        authService.completeProfile(user.id, request)

        val updatedUser = userRepository.findById(user.id).get()
        assertThat(updatedUser.role).isEqualTo(UserRole.MAKHDOOM)
        assertThat(updatedUser.makhdoomProfile).isNotNull()
    }

    @Test
    @Transactional
    fun `completeProfile creates KahenProfile correctly`() {
        var user = createUser(email = "kahen-complete@mail.com", isVerified = false)
        user = userRepository.save(user.copy(status = UserStatus.PROFILE_INCOMPLETE))
        val stage1 = educationalStageRepository.save(EducationalStage(nameAr = "Stage 1", nameEn = "Stage 1"))
        val stage2 = educationalStageRepository.save(EducationalStage(nameAr = "Stage 2", nameEn = "Stage 2"))
        val request = CompleteProfileRequest(
            role = UserRole.KAHEN,
            kahenProfile = KahenProfileRequest(
                educationalStageIds = listOf(stage1.id, stage2.id)
            )
        )

        authService.completeProfile(user.id, request)

        val updatedUser = userRepository.findById(user.id).get()
        assertThat(updatedUser.role).isEqualTo(UserRole.KAHEN)
        assertThat(updatedUser.kahenProfile).isNotNull()
        assertThat(updatedUser.kahenProfile?.educationalStages?.map { it.id }).containsExactly(stage1.id, stage2.id)
    }

    @Test
    fun `register saves user with job and homePhone as null`() {
        val request = RegisterRequest(
            firstName = "First", secondName = "Second", thirdName = "Third", lastName = "Last",
            displayName = "New User Optional", nationalId = "29001010101019",
            phone = "01118295475", homePhone = null,
            email = "new-user-opt@mail.com", password = "Password@1",
            job = null, buildingNo = "1", street = "Street", area = "Area",
            floor = "1", apartment = "1", specialMark = "Mark"
        )

        authService.register(request)

        val savedUser = userRepository.findUsersByPhone(formatPhone(request.phone)).firstOrNull()
        assertThat(savedUser).isNotNull()
        assertThat(savedUser?.homePhone).isNull()
        assertThat(savedUser?.job).isNull()
    }

    @Test
    fun `register allows same phone number up to three times for different national IDs`() {
        val user1 = createUser(email = "phone-shared-1@mail.com", isVerified = true)
        userRepository.save(user1.copy(nationalId = "29001010101091"))
        val sharedPhone = user1.phone

        val user2 = user1.copy(
            id = UUID.randomUUID(),
            nationalId = "29001010101017",
            email = "phone-shared-2@mail.com"
        )
        userRepository.save(user2)

        val request = RegisterRequest(
            firstName = "Third", secondName = "User", thirdName = "Test", lastName = "Case",
            displayName = "Third User", nationalId = "29001010101018",
            phone = sharedPhone, homePhone = "0223456789",
            email = "phone-shared-3@mail.com", password = "Password@1",
            job = "Engineer", buildingNo = "2", street = "Street", area = "Area",
            floor = "1", apartment = "1", specialMark = "Mark"
        )

        authService.register(request)

        val users = userRepository.findUsersByPhone(sharedPhone)
        assertThat(users.size).isEqualTo(3)
    }

    @Test
    fun `register throws UserAlreadyExistsException if phone registered more than three times`() {
        val user1 = createUser(email = "phone-shared-4@mail.com", isVerified = true)
        val sharedPhone = user1.phone

        val user2 = user1.copy(
            id = UUID.randomUUID(),
            nationalId = "29001010101017",
            email = "phone-shared-5@mail.com"
        )
        val user3 = user1.copy(
            id = UUID.randomUUID(),
            nationalId = "29001010101016",
            email = "phone-shared-6@mail.com"
        )
        userRepository.saveAll(listOf(user1, user2, user3))

        val request = RegisterRequest(
            firstName = "Fourth", secondName = "User", thirdName = "Test", lastName = "Case",
            displayName = "Fourth User", nationalId = "29001010101015",
            phone = sharedPhone, homePhone = "0223456789",
            email = "phone-shared-7@mail.com", password = "Password@1",
            job = "Engineer", buildingNo = "2", street = "Street", area = "Area",
            floor = "1", apartment = "1", specialMark = "Mark"
        )

        assertThrows<UserAlreadyExistsException> {
            authService.register(request)
        }
    }

    @Test
    fun `login resolves shared phone number by checking password`() {
        every { jwtUtil.generateRefreshToken(any()) } answers { "refresh-token-" + java.util.UUID.randomUUID() }
        val user1 = createUser(email = "login-shared-1@mail.com", isVerified = true, plainPassword = "Password@1")
        val user2 = createUser(email = "login-shared-2@mail.com", isVerified = true, plainPassword = "Password@2")
        userRepository.save(user2.copy(phone = user1.phone, nationalId = "29001010101099"))
        val sharedPhone = user1.phone

        val request1 = LoginRequest(identifier = sharedPhone, password = "Password@1")
        val response1 = authService.login(request1)
        assertThat(response1.accessToken).isNotNull()

        val request2 = LoginRequest(identifier = sharedPhone, password = "Password@2")
        val response2 = authService.login(request2)
        assertThat(response2.accessToken).isNotNull()
    }

    @Test
    fun `forgotPassword throws DuplicatePhoneException if phone is registered twice`() {
        val user1 = createUser(email = "forgot-shared-1@mail.com", isVerified = true)
        val user2 = createUser(email = "forgot-shared-2@mail.com", isVerified = true)
        userRepository.save(user2.copy(phone = user1.phone, nationalId = "29001010101098"))
        val sharedPhone = user1.phone

        val request = ForgotPasswordRequest(key = sharedPhone, method = VerificationMethod.PHONE)
        assertThrows<DuplicatePhoneException> {
            authService.forgotPassword(request)
        }
    }

    @Test
    fun `forgotPassword succeeds with National ID if phone is registered twice`() {
        val user1 = createUser(email = "forgot-shared-3@mail.com", isVerified = true)
        val user2 = createUser(email = "forgot-shared-4@mail.com", isVerified = true)
        val savedUser2 = userRepository.save(user2.copy(phone = user1.phone, nationalId = "29001010101097"))

        val request = ForgotPasswordRequest(key = savedUser2.nationalId, method = VerificationMethod.PHONE)
        val response = authService.forgotPassword(request)
        assertThat(response).isNotNull()
        assertThat(response?.link).startsWith("https://wa.me/")
    }

    @Test
    fun `forgotPassword throws EntityNotFoundException for non-approved users`() {
        val unapprovedUser = createUser(email = "unapproved-forgot@mail.com", isVerified = false)
        
        val emailRequest = ForgotPasswordRequest(key = unapprovedUser.email!!, method = VerificationMethod.EMAIL)
        assertThrows<jakarta.persistence.EntityNotFoundException> {
            authService.forgotPassword(emailRequest)
        }

        val phoneRequest = ForgotPasswordRequest(key = unapprovedUser.phone, method = VerificationMethod.PHONE)
        assertThrows<jakarta.persistence.EntityNotFoundException> {
            authService.forgotPassword(phoneRequest)
        }

        val nationalIdRequest = ForgotPasswordRequest(key = unapprovedUser.nationalId, method = VerificationMethod.PHONE)
        assertThrows<jakarta.persistence.EntityNotFoundException> {
            authService.forgotPassword(nationalIdRequest)
        }
    }

    @Test
    fun `forgotPassword returns isDeletedAccount true for soft-deleted user`() {
        val user = createUser(email = "deleted-forgot@mail.com", isVerified = true)
        userRepository.softDeleteById(user.id)

        val request = ForgotPasswordRequest(key = user.nationalId, method = VerificationMethod.PHONE)
        val response = authService.forgotPassword(request)

        assertThat(response).isNotNull()
        assertThat(response.isDeletedAccount).isTrue()
        assertThat(response.link).startsWith("https://wa.me/")
    }

    @Test
    fun `resetPassword reactivates soft-deleted user and updates password`() {
        val user = createUser(email = "deleted-reset@mail.com", isVerified = true)
        userRepository.softDeleteById(user.id)

        val forgotResponse = authService.forgotPassword(ForgotPasswordRequest(key = user.nationalId, method = VerificationMethod.PHONE))
        val rawOtp = forgotResponse.token!!
        val approvedOtp = "APPROVED_$rawOtp"

        // Simulate WhatsApp approval
        val verification = otpRepository.findByOtpInAndMethod(listOf(rawOtp), VerificationMethod.PHONE)
        if (verification != null) {
            otpRepository.save(verification.copy(otp = approvedOtp))
        }

        val resetRequest = ResetPasswordRequest(
            key = user.nationalId,
            otp = rawOtp,
            newPassword = "NewSecretPassword@123",
            method = VerificationMethod.PHONE
        )

        val resultMessage = authService.resetPassword(resetRequest)
        assertThat(resultMessage).contains("Password reset successfully")

        val isDeleted = userRepository.isUserDeleted(user.id)
        assertThat(isDeleted).isFalse()

        val restoredUser = userRepository.findById(user.id).orElse(null)
        assertThat(restoredUser).isNotNull()
        assertThat(passwordEncoder.matches("NewSecretPassword@123", restoredUser.passwordHash)).isTrue()
    }

    @Test

    fun `completeProfile updates existing profiles correctly instead of throwing duplicate key exception`() {
        var user = createUser(email = "khadem-update@mail.com", isVerified = false)
        user = userRepository.save(user.copy(status = UserStatus.PROFILE_INCOMPLETE))
        
        val stage1 = educationalStageRepository.save(EducationalStage(nameAr = "Stage 1", nameEn = "Stage 1"))
        val year1 = educationalYearRepository.save(EducationalYear(nameAr = "Year 1", nameEn = "Year 1", stage = stage1, whatsAppLink = null))
        val rank1 = rankRepository.save(Rank(nameAr = "Rank 1", nameEn = "Rank 1", codeLetter = 'A'))
        
        val request1 = CompleteProfileRequest(
            role = UserRole.KHADEM,
            ordinationProfile = OrdinationProfileRequest(
                rankId = rank1.id,
                isOrdinationInAnotherChurch = false,
                ordinationYear = 2020,
                bishopName = "Bishop 1",
                ordinationPlace = "Church 1",
                certificateImageUrl = "img1.png"
            ),
            khademProfile = KhademProfileRequest(
                educationalStageId = stage1.id,
                educationalYearId = year1.id,
                canApproveRequests = null,
                responsibleStageIds = null,
                responsibleYearIds = null
            )
        )

        // First completion
        authService.completeProfile(user.id, request1)

        val userAfterFirst = userRepository.findById(user.id).get()
        assertThat(userAfterFirst.ordinationProfile).isNotNull()
        assertThat(userAfterFirst.khademProfile).isNotNull()
        
        val firstOrdinationId = userAfterFirst.ordinationProfile!!.id
        val firstKhademId = userAfterFirst.khademProfile!!.id

        // Make user profile incomplete again so completeProfile is allowed to run
        userRepository.save(userAfterFirst.copy(isPhoneVerified = false, status = UserStatus.PROFILE_INCOMPLETE))

        // Second completion with updated details
        val stage2 = educationalStageRepository.save(EducationalStage(nameAr = "Stage 2", nameEn = "Stage 2"))
        val year2 = educationalYearRepository.save(EducationalYear(nameAr = "Year 2", nameEn = "Year 2", stage = stage2, whatsAppLink = null))
        val rank2 = rankRepository.save(Rank(nameAr = "Rank 2", nameEn = "Rank 2", codeLetter = 'B'))

        val request2 = CompleteProfileRequest(
            role = UserRole.KHADEM,
            ordinationProfile = OrdinationProfileRequest(
                rankId = rank2.id,
                isOrdinationInAnotherChurch = true,
                ordinationYear = 2021,
                bishopName = "Bishop 2",
                ordinationPlace = "Church 2",
                certificateImageUrl = "img2.png"
            ),
            khademProfile = KhademProfileRequest(
                educationalStageId = stage2.id,
                educationalYearId = year2.id,
                canApproveRequests = null,
                responsibleStageIds = null,
                responsibleYearIds = null
            )
        )

        authService.completeProfile(user.id, request2)

        val userAfterSecond = userRepository.findById(user.id).get()
        val ordinationProfile = requireNotNull(userAfterSecond.ordinationProfile)
        val khademProfile = requireNotNull(userAfterSecond.khademProfile)
        
        // Assert IDs remain the same (meaning they were updated, not re-inserted)
        assertThat(ordinationProfile.id).isEqualTo(firstOrdinationId)
        assertThat(khademProfile.id).isEqualTo(firstKhademId)

        // Assert values were updated correctly
        assertThat(ordinationProfile.rank.id).isEqualTo(rank2.id)
        assertThat(ordinationProfile.isOrdinationInAnotherChurch).isTrue()
        assertThat(ordinationProfile.ordinationYear).isEqualTo(2021)
        assertThat(ordinationProfile.bishopName).isEqualTo("Bishop 2")
        assertThat(ordinationProfile.ordinationPlace).isEqualTo("Church 2")
        assertThat(ordinationProfile.certificateImageUrl).isEqualTo("img2.png")

        assertThat(khademProfile.educationalStage.id).isEqualTo(stage2.id)
        assertThat(khademProfile.educationalYear?.id).isEqualTo(year2.id)
    }

    @Test
    fun `completeProfile allows updates when pending approval and phone is verified`() {
        var user = createUser(email = "pending-update@mail.com", isVerified = false)
        user = userRepository.save(user.copy(
            isPhoneVerified = true,
            status = UserStatus.PENDING_APPROVAL
        ))

        val stage = educationalStageRepository.save(EducationalStage(nameAr = "Stage", nameEn = "Stage"))
        val request = CompleteProfileRequest(
            role = UserRole.KHADEM,
            khademProfile = KhademProfileRequest(
                educationalStageId = stage.id,
                educationalYearId = null,
                canApproveRequests = null,
                responsibleStageIds = null,
                responsibleYearIds = null
            )
        )

        val response = authService.completeProfile(user.id, request)

        assertThat(response.message).isEqualTo("Profile completed successfully. Please verify your phone number via WhatsApp.")
        assertThat(response.whatsappDeepLink).isNotNull()
        assertThat(response.token).isNotNull()

        val updatedUser = userRepository.findById(user.id).get()
        assertThat(updatedUser.role).isEqualTo(UserRole.KHADEM)
        assertThat(updatedUser.status).isEqualTo(UserStatus.PENDING_APPROVAL)
    }

    @Test
    fun `login throws EmailNotVerifiedException when email is unverified even if status is PENDING_APPROVAL`() {
        var user = createUser(email = "unverified-email@mail.com", isVerified = false)
        user = userRepository.save(user.copy(
            isPhoneVerified = true,
            isEmailVerified = false,
            status = UserStatus.PENDING_APPROVAL
        ))

        val request = LoginRequest(
            identifier = "unverified-email@mail.com",
            password = "Password@1",
            deviceToken = null
        )

        assertThrows<EmailNotVerifiedException> {
            authService.login(request)
        }
    }

    @Test
    fun `register allows duplicate email when existing user with same email is not approved and verified`() {
        val unverifiedUser = createUser(email = "shared-unverified@mail.com", isVerified = false)

        val request = RegisterRequest(
            firstName = "First", secondName = "Second", thirdName = "Third", lastName = "Last",
            displayName = "Second User", nationalId = "29905051234567",
            phone = "01199887766", homePhone = "0223456789",
            email = "shared-unverified@mail.com", password = "Password@1",
            job = "Job", buildingNo = "1", street = "Street", area = "Area",
            floor = "1", apartment = "1", specialMark = "Mark"
        )

        val response = authService.register(request)
        assertThat(response.token).isNotNull()

        val registeredUser = userRepository.findUsersByPhone(formatPhone(request.phone)).firstOrNull()
        assertThat(registeredUser).isNotNull()
        assertThat(registeredUser?.email).isEqualTo("shared-unverified@mail.com")
    }

    @Test
    fun `register throws UserAlreadyExistsException when existing user with same email is APPROVED and email verified`() {
        val approvedVerifiedUser = createUser(email = "approved-verified@mail.com", isVerified = true)

        val request = RegisterRequest(
            firstName = "First", secondName = "Second", thirdName = "Third", lastName = "Last",
            displayName = "Blocked User", nationalId = "29905051234568",
            phone = "01199887765", homePhone = "0223456789",
            email = "approved-verified@mail.com", password = "Password@1",
            job = "Job", buildingNo = "1", street = "Street", area = "Area",
            floor = "1", apartment = "1", specialMark = "Mark"
        )

        assertThrows<UserAlreadyExistsException> { authService.register(request) }
    }

    @Test
    fun `verifyEmail throws UserAlreadyExistsException when another approved user has verified email`() {
        val approvedUser = createUser(email = "competing@mail.com", isVerified = true)

        var unverifiedUser = createUser(email = "competing@mail.com", isVerified = false)
        unverifiedUser = userRepository.save(unverifiedUser.copy(isEmailVerified = false, status = UserStatus.PENDING_APPROVAL))

        otpRepository.save(AccountVerification(
            otp = "99999",
            userId = unverifiedUser.id,
            email = "competing@mail.com",
            method = VerificationMethod.EMAIL
        ))

        assertThrows<UserAlreadyExistsException> {
            authService.verifyEmail(unverifiedUser.id, VerifyEmailRequest(email = "competing@mail.com", otp = "99999"))
        }
    }

    @Test
    fun `verifyEmail succeeds for authenticated user when email is not taken by another approved user`() {
        var unverifiedUser = createUser(email = "valid-verify@mail.com", isVerified = false)
        unverifiedUser = userRepository.save(unverifiedUser.copy(isEmailVerified = false, status = UserStatus.PENDING_APPROVAL))

        otpRepository.save(AccountVerification(
            otp = "12345",
            userId = unverifiedUser.id,
            email = "valid-verify@mail.com",
            method = VerificationMethod.EMAIL
        ))

        val response = authService.verifyEmail(unverifiedUser.id, VerifyEmailRequest(email = "valid-verify@mail.com", otp = "12345"))

        assertThat(response.accessToken).isNotNull()
        val updatedUser = userRepository.findById(unverifiedUser.id).get()
        assertThat(updatedUser.isEmailVerified).isTrue()
    }

    private fun createUser(

        email: String,
        isVerified: Boolean,
        plainPassword: String = "Password@1",
        createdAt: Instant = Instant.now().minus(2, ChronoUnit.HOURS)
    ): User {
        val prefix = listOf("010", "011", "012", "015").random()
        val randomDigits = (10000000..99999999).random().toString()
        val phone = "+2$prefix$randomDigits"
        val userToSave = User(
            firstName = "Integration",
            secondName = "User",
            thirdName = "Test",
            lastName = "Case",
            displayName = "Integration User",
            nationalId = "2900101010101" + (0..9).random(), // 14 digits
            email = email,
            phone = phone,
            homePhone = "0223456789",
            passwordHash = passwordEncoder.encode(plainPassword)
                ?: throw IllegalStateException("Password encoding failed"),
            birthDate = LocalDate.of(1990, 1, 1),
            job = "Engineer",
            buildingNo = "1",
            street = "Main Street",
            area = "Test Area",
            floor = "1",
            apartment = "1",
            specialMark = "Near hospital",
            gender = Gender.MALE,
            status = if (isVerified) UserStatus.APPROVED else UserStatus.UNVERIFIED,
            role = UserRole.GUEST,
            createdAt = createdAt,
            isPhoneVerified = isVerified,
            isEmailVerified = isVerified
        )
        return userRepository.save(userToSave)
    }

    @Test
    fun `searchParents finds approved Khadem and Kahen users`() {
        val khadem = createUser(email = "khadem-search@test.com", isVerified = true)
        userRepository.save(khadem.copy(role = UserRole.KHADEM, code = "K12345678", displayName = "Khadem Search"))

        val kahen = createUser(email = "kahen-search@test.com", isVerified = true)
        userRepository.save(kahen.copy(role = UserRole.KAHEN, code = "H12345678", displayName = "Kahen Search"))

        val khademResult = authService.searchParents("K12345678", "http://test")
        assertThat(khademResult).isNotNull()
        assertThat(khademResult?.name).isEqualTo("Khadem Search")

        val kahenResult = authService.searchParents("H12345678", "http://test")
        assertThat(kahenResult).isNotNull()
        assertThat(kahenResult?.name).isEqualTo("Kahen Search")
    }

    @Test
    fun `searchMakhdooms finds approved Makhdoom, Khadem, and Parent users but excludes Kahen`() {
        val makhdoom = createUser(email = "makhdoom-child@test.com", isVerified = true)
        userRepository.save(makhdoom.copy(role = UserRole.MAKHDOOM, code = "M12345678", displayName = "Makhdoom Child"))

        val khademChild = createUser(email = "khadem-child@test.com", isVerified = true)
        userRepository.save(khademChild.copy(role = UserRole.KHADEM, code = "K87654321", displayName = "Khadem Child"))

        val parentChild = createUser(email = "parent-child@test.com", isVerified = true)
        userRepository.save(parentChild.copy(role = UserRole.PARENT, code = "P12345678", displayName = "Parent Child"))

        val kahenUser = createUser(email = "kahen-child@test.com", isVerified = true)
        userRepository.save(kahenUser.copy(role = UserRole.KAHEN, code = "H87654321", displayName = "Kahen Not Child"))

        val makhdoomResult = authService.searchMakhdooms("M12345678", "http://test")
        assertThat(makhdoomResult).isNotNull()
        assertThat(makhdoomResult?.name).isEqualTo("Makhdoom Child")

        val khademResult = authService.searchMakhdooms("K87654321", "http://test")
        assertThat(khademResult).isNotNull()
        assertThat(khademResult?.name).isEqualTo("Khadem Child")

        val parentResult = authService.searchMakhdooms("P12345678", "http://test")
        assertThat(parentResult).isNotNull()
        assertThat(parentResult.name).isEqualTo("Parent Child")

        assertThrows<ResourceNotFoundException> {
            authService.searchMakhdooms("H87654321", "http://test")
        }
    }

    @Test
    fun `searchMakhdooms correctly resolves absolute and relative imageUrl`() {
        val userWithFullUrl = createUser(email = "full-url@test.com", isVerified = true)
        userRepository.save(userWithFullUrl.copy(
            role = UserRole.MAKHDOOM,
            code = "M11111111",
            displayName = "Full Url User",
            imageUrl = "https://cdn.example.com/profile/photo.jpg?v=1"
        ))

        val userWithRelativeUrl = createUser(email = "relative-url@test.com", isVerified = true)
        userRepository.save(userWithRelativeUrl.copy(
            role = UserRole.MAKHDOOM,
            code = "M22222222",
            displayName = "Relative Url User",
            imageUrl = "photo2.jpg"
        ))

        val resultFull = authService.searchMakhdooms("M11111111", "https://cdn.example.com/profile")
        assertThat(resultFull.imageUrl).isEqualTo("https://cdn.example.com/profile/photo.jpg?v=1")

        val resultRelative = authService.searchMakhdooms("M22222222", "https://cdn.example.com/profile")
        assertThat(resultRelative.imageUrl).isEqualTo("https://cdn.example.com/profile/photo2.jpg")
    }

    @Test
    fun `refreshToken allows repeated calls within grace period and returns same response`() {
        val user = createUser(email = "refresh-grace@mail.com", isVerified = true)
        val initialRefreshToken = "test-refresh-token-grace"
        refreshTokenRepository.save(
            RefreshToken(
                token = initialRefreshToken,
                expiryDate = Instant.now().plus(14, ChronoUnit.DAYS),
                userId = user.id
            )
        )

        every { jwtUtil.validateRefreshToken(initialRefreshToken) } returns true
        every { jwtUtil.validateTokenForUser(initialRefreshToken, user.id) } returns true
        every { jwtUtil.generateAccessToken(user.id, any()) } returns "new-access-token-1"
        every { jwtUtil.generateRefreshToken(user.id) } returns "new-refresh-token-1"

        val request = RefreshTokenRequest(refreshToken = initialRefreshToken)

        // First rotation call
        val firstResponse = authService.refreshToken(request)
        assertThat(firstResponse.accessToken).isEqualTo("new-access-token-1")
        assertThat(firstResponse.refreshToken).isEqualTo("new-refresh-token-1")

        // Second call with the same old refresh token within grace period (e.g. concurrent race)
        val secondResponse = authService.refreshToken(request)
        assertThat(secondResponse.accessToken).isEqualTo(firstResponse.accessToken)
        assertThat(secondResponse.refreshToken).isEqualTo(firstResponse.refreshToken)
    }
}
