package org.teEcclesia.identity.integration

import com.fasterxml.jackson.databind.ObjectMapper
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.support.ReloadableResourceBundleMessageSource
import org.springframework.http.MediaType
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.teEcclesia.i18n.I18nService
import org.teEcclesia.identity.IdentityTestApplication
import org.teEcclesia.identity.api.controller.AuthController
import org.teEcclesia.identity.api.dto.request.RefreshTokenRequest
import org.teEcclesia.identity.exception.GlobalExceptionHandler
import org.teEcclesia.identity.service.AuthService
import org.teEcclesia.identity.service.UserService
import java.util.Locale

@SpringBootTest(classes = [IdentityTestApplication::class])
@ActiveProfiles("test")
@TestPropertySource(
    properties = [
        "spring.datasource.url=jdbc:h2:mem:auth_refresh_int_test;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect"
    ]
)
class AuthRefreshTokenIntegrationTest {

    @Autowired private lateinit var authService: AuthService
    @Autowired private lateinit var userService: UserService
    @Autowired private lateinit var objectMapper: ObjectMapper

    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        val messageSource = ReloadableResourceBundleMessageSource().apply {
            setBasename("classpath:messages")
            setDefaultEncoding("UTF-8")
            setFallbackToSystemLocale(false)
            setDefaultLocale(Locale.forLanguageTag("ar"))
        }
        val i18nService = I18nService(messageSource)
        mockMvc = MockMvcBuilders.standaloneSetup(
            AuthController(authService, userService, "https://cdn.test", "profile")
        )
            .setControllerAdvice(GlobalExceptionHandler(i18nService))
            .build()
    }

    @Test
    fun `refresh returns 401 Unauthorized on invalid refresh token`() {
        val request = RefreshTokenRequest(refreshToken = "non-existent-invalid-token", deviceToken = null)

        mockMvc.perform(
            post("/api/v1/identity/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request))
        )
            .andExpect(status().isUnauthorized)
            .andExpect(jsonPath("$.status").value(401))
    }

    @Test
    fun `refresh-registration returns 401 Unauthorized on invalid refresh token`() {
        val request = RefreshTokenRequest(refreshToken = "non-existent-invalid-token", deviceToken = null)

        mockMvc.perform(
            post("/api/v1/identity/auth/refresh-registration")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request))
        )
            .andExpect(status().isUnauthorized)
            .andExpect(jsonPath("$.status").value(401))
    }
}
