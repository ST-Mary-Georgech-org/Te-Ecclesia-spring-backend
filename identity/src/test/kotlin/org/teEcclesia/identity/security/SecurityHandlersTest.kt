package org.teEcclesia.identity.security

import com.fasterxml.jackson.databind.ObjectMapper
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.context.i18n.LocaleContextHolder
import org.springframework.context.support.ReloadableResourceBundleMessageSource
import org.springframework.mock.web.MockFilterChain
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.security.access.AccessDeniedException
import org.springframework.security.authentication.BadCredentialsException
import org.springframework.security.core.context.SecurityContextHolder
import org.teEcclesia.i18n.I18nService
import org.teEcclesia.identity.entity.enums.UserRole
import org.teEcclesia.identity.security.handler.AuthErrorResponder
import org.teEcclesia.identity.security.handler.CustomAccessDeniedHandler
import org.teEcclesia.identity.security.handler.CustomAuthenticationEntryPoint
import java.util.Base64
import java.util.Locale
import java.util.UUID

class SecurityHandlersTest {

    private lateinit var i18nService: I18nService
    private val objectMapper = ObjectMapper()
    private lateinit var entryPoint: CustomAuthenticationEntryPoint
    private lateinit var accessDeniedHandler: CustomAccessDeniedHandler

    @BeforeEach
    fun setUp() {
        SecurityContextHolder.clearContext()
        val messageSource = ReloadableResourceBundleMessageSource().apply {
            setBasename("classpath:messages")
            setDefaultEncoding("UTF-8")
            setFallbackToSystemLocale(false)
            setDefaultLocale(Locale.forLanguageTag("ar"))
        }
        i18nService = I18nService(messageSource)
        entryPoint = CustomAuthenticationEntryPoint(i18nService, objectMapper)
        accessDeniedHandler = CustomAccessDeniedHandler(i18nService, objectMapper)
        LocaleContextHolder.setLocale(Locale.forLanguageTag("ar"))
    }

    @AfterEach
    fun tearDown() {
        SecurityContextHolder.clearContext()
        LocaleContextHolder.resetLocaleContext()
    }

    @Test
    fun `CustomAuthenticationEntryPoint returns 401 with Arabic message by default`() {
        val request = MockHttpServletRequest()
        val response = MockHttpServletResponse()

        entryPoint.commence(request, response, BadCredentialsException("Unauthenticated"))

        assertThat(response.status).isEqualTo(401)
        assertThat(response.contentType).contains("application/json")
        assertThat(response.characterEncoding).isEqualTo("UTF-8")

        val responseBody = response.contentAsString
        assertThat(responseBody).contains("يجب تسجيل الدخول أولاً للمتابعة")
        assertThat(responseBody).contains("\"status\":401")
    }

    @Test
    fun `CustomAccessDeniedHandler returns 403 with Arabic message by default`() {
        val request = MockHttpServletRequest()
        val response = MockHttpServletResponse()

        accessDeniedHandler.handle(request, response, AccessDeniedException("Forbidden"))

        assertThat(response.status).isEqualTo(403)
        assertThat(response.contentType).contains("application/json")
        assertThat(response.characterEncoding).isEqualTo("UTF-8")

        val responseBody = response.contentAsString
        assertThat(responseBody).contains("ليس لديك الصلاحية لتنفيذ هذا الإجراء")
        assertThat(responseBody).contains("\"status\":403")
    }

    @Test
    fun `JwtUtil embeds role in access token and JwtFilter sets authority without DB query`() {
        val secret = Base64.getEncoder().encodeToString(
            "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef".toByteArray()
        )
        val jwtUtil = JwtUtil(secret)
        val authErrorResponder = AuthErrorResponder(i18nService, objectMapper)
        val jwtFilter = JwtFilter(jwtUtil, authErrorResponder)
        val userId = UUID.randomUUID()

        val token = jwtUtil.generateAccessToken(userId, listOf(UserRole.ADMIN.name))
        assertThat(jwtUtil.extractRoles(token)).containsExactly(UserRole.ADMIN.name)

        val request = MockHttpServletRequest("GET", "/api/v1/audit/entities").apply {
            servletPath = "/api/v1/audit/entities"
            addHeader("Authorization", "Bearer $token")
        }
        val response = MockHttpServletResponse()

        jwtFilter.doFilter(request, response, MockFilterChain())

        val auth = SecurityContextHolder.getContext().authentication
        assertThat(auth).isNotNull()
        assertThat(auth?.principal).isEqualTo(userId)
        assertThat(auth?.authorities?.map { it.authority }).containsExactly("ROLE_ADMIN")
        assertThat(SecurityContextUtils.getCurrentUserRole()).isEqualTo(UserRole.ADMIN)
    }
}
