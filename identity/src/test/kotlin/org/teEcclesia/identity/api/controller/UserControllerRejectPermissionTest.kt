package org.teEcclesia.identity.api.controller

import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.http.HttpStatus
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import org.teEcclesia.identity.api.dto.request.ActionReasonRequest
import org.teEcclesia.identity.entity.KhademProfile
import org.teEcclesia.identity.entity.User
import org.teEcclesia.identity.entity.enums.Gender
import org.teEcclesia.identity.entity.enums.UserRole
import org.teEcclesia.identity.entity.enums.UserStatus
import org.teEcclesia.identity.entity.lookups.EducationalStage
import org.teEcclesia.identity.exception.UnauthorizedException
import org.teEcclesia.identity.service.UserService
import java.time.LocalDate
import java.util.UUID
import com.google.common.truth.Truth.assertThat

class UserControllerRejectPermissionTest {

    private val userService: UserService = mockk(relaxed = true)
    private lateinit var controller: UserController

    @BeforeEach
    fun setUp() {
        SecurityContextHolder.clearContext()
        controller = UserController(userService)
    }

    @AfterEach
    fun tearDown() {
        SecurityContextHolder.clearContext()
    }

    @Test
    fun `rejectUser throws UnauthorizedException when KHADEM lacks canApproveRequests`() {
        val khademId = UUID.randomUUID()
        val targetId = UUID.randomUUID()
        SecurityContextHolder.getContext().authentication = UsernamePasswordAuthenticationToken(
            khademId,
            null,
            listOf(SimpleGrantedAuthority("ROLE_KHADEM"))
        )
        val khademUser = buildKhademUser(khademId, canApproveRequests = false)
        every { userService.findProfileById(khademId) } returns khademUser

        assertThrows<UnauthorizedException> {
            controller.rejectUser(khademId, targetId, ActionReasonRequest(reason = "Incomplete docs"))
        }
        verify(exactly = 0) { userService.rejectUser(any(), any(), any()) }
    }

    @Test
    fun `rejectUser succeeds when KHADEM has canApproveRequests true`() {
        val khademId = UUID.randomUUID()
        val targetId = UUID.randomUUID()
        SecurityContextHolder.getContext().authentication = UsernamePasswordAuthenticationToken(
            khademId,
            null,
            listOf(SimpleGrantedAuthority("ROLE_KHADEM"))
        )
        val khademUser = buildKhademUser(khademId, canApproveRequests = true)
        every { userService.findProfileById(khademId) } returns khademUser

        val response = controller.rejectUser(khademId, targetId, ActionReasonRequest(reason = "Invalid data"))

        assertThat(response.statusCode).isEqualTo(HttpStatus.OK)
        verify(exactly = 1) { userService.rejectUser(targetId, "Invalid data", callerId = khademId) }
    }

    @Test
    fun `rejectUser succeeds for ADMIN without DB profile lookup`() {
        val adminId = UUID.randomUUID()
        val targetId = UUID.randomUUID()
        SecurityContextHolder.getContext().authentication = UsernamePasswordAuthenticationToken(
            adminId,
            null,
            listOf(SimpleGrantedAuthority("ROLE_ADMIN"))
        )

        val response = controller.rejectUser(adminId, targetId, ActionReasonRequest(reason = "Rejected"))

        assertThat(response.statusCode).isEqualTo(HttpStatus.OK)
        verify(exactly = 1) { userService.rejectUser(targetId, "Rejected", callerId = adminId) }
        verify(exactly = 0) { userService.findProfileById(any()) }
    }

    private fun buildKhademUser(id: UUID, canApproveRequests: Boolean): User {
        val stage = EducationalStage(id = 1L, nameAr = "المرحلة", nameEn = "Stage")
        val base = User(
            id = id,
            firstName = "Khadem",
            secondName = "A",
            thirdName = "B",
            lastName = "C",
            displayName = "Khadem A",
            nationalId = "30000000000001",
            phone = "+201200000001",
            email = "khadem@test.com",
            passwordHash = "hash",
            gender = Gender.MALE,
            birthDate = LocalDate.of(1995, 1, 1),
            role = UserRole.KHADEM,
            status = UserStatus.APPROVED,
            buildingNo = "1",
            street = "Street",
            area = "Area",
            floor = "1",
            specialMark = "Mark"
        )
        return base.copy(
            khademProfile = KhademProfile(
                user = base,
                educationalStage = stage,
                canApproveRequests = canApproveRequests
            )
        )
    }
}
