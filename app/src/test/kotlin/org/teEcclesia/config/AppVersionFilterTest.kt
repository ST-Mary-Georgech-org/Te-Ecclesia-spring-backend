package org.teEcclesia.config

import com.fasterxml.jackson.databind.ObjectMapper
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.context.support.StaticMessageSource
import org.springframework.mock.web.MockFilterChain
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.web.servlet.i18n.AcceptHeaderLocaleResolver
import org.teEcclesia.i18n.I18nService
import java.util.Locale

class AppVersionFilterTest {

    private lateinit var properties: AppVersionProperties
    private lateinit var filter: AppVersionFilter
    private val objectMapper = ObjectMapper()

    @BeforeEach
    fun setup() {
        properties = AppVersionProperties().apply {
            adults = VersionTarget().apply { min = "1.4.31" }
            kids = VersionTarget().apply { min = "1.2.0" }
        }
        val messageSource = StaticMessageSource().apply {
            addMessage(
                "error.app.update_required",
                Locale.forLanguageTag("ar"),
                "يرجى تحديث التطبيق إلى أحدث إصدار للمتابعة"
            )
            addMessage(
                "error.app.update_required",
                Locale.forLanguageTag("en"),
                "Please update the app to the latest version to continue"
            )
        }
        val localeResolver = AcceptHeaderLocaleResolver().apply {
            setDefaultLocale(Locale.forLanguageTag("ar"))
            setSupportedLocales(listOf(Locale.forLanguageTag("ar"), Locale.forLanguageTag("en")))
        }
        filter = AppVersionFilter(
            appVersionProperties = properties,
            i18nService = I18nService(messageSource),
            localeResolver = localeResolver,
            objectMapper = objectMapper
        )
    }

    @Test
    fun `request without headers passes through`() {
        val request = MockHttpServletRequest("GET", "/api/v1/identity/profile")
        val response = MockHttpServletResponse()
        val chain = MockFilterChain()

        filter.doFilter(request, response, chain)

        assertEquals(200, response.status)
        assertTrue(chain.request != null)
    }

    @Test
    fun `internal and swagger paths are excluded`() {
        val internalRequest = MockHttpServletRequest("GET", "/api/v1/internal/email").apply {
            addHeader(AppVersionFilter.HEADER_APP_TYPE, "ADULTS")
            addHeader(AppVersionFilter.HEADER_APP_VERSION, "1.0.0")
        }
        val swaggerRequest = MockHttpServletRequest("GET", "/swagger-ui/index.html").apply {
            addHeader(AppVersionFilter.HEADER_APP_TYPE, "ADULTS")
            addHeader(AppVersionFilter.HEADER_APP_VERSION, "1.0.0")
        }
        val internalResponse = MockHttpServletResponse()
        val swaggerResponse = MockHttpServletResponse()
        val internalChain = MockFilterChain()
        val swaggerChain = MockFilterChain()

        filter.doFilter(internalRequest, internalResponse, internalChain)
        filter.doFilter(swaggerRequest, swaggerResponse, swaggerChain)

        assertEquals(200, internalResponse.status)
        assertEquals(200, swaggerResponse.status)
        assertTrue(internalChain.request != null)
        assertTrue(swaggerChain.request != null)
    }

    @Test
    fun `adults version below min returns 426 with localized Arabic message`() {
        val request = MockHttpServletRequest("GET", "/api/v1/exams").apply {
            addHeader(AppVersionFilter.HEADER_APP_TYPE, "ADULTS")
            addHeader(AppVersionFilter.HEADER_APP_VERSION, "1.4.30")
        }
        val response = MockHttpServletResponse()
        val chain = MockFilterChain()

        filter.doFilter(request, response, chain)

        assertEquals(426, response.status)
        assertFalse(chain.request != null)
        val body = objectMapper.readTree(response.contentAsString)
        assertEquals(426, body["status"].asInt())
        assertEquals("1.4.31", body["minVersion"].asText())
        assertEquals("يرجى تحديث التطبيق إلى أحدث إصدار للمتابعة", body["message"].asText())
    }

    @Test
    fun `adults version below min returns English message when Accept-Language is en`() {
        val request = MockHttpServletRequest("GET", "/api/v1/exams").apply {
            addHeader(AppVersionFilter.HEADER_APP_TYPE, "ADULTS")
            addHeader(AppVersionFilter.HEADER_APP_VERSION, "1.3.99")
            addHeader("Accept-Language", "en")
        }
        val response = MockHttpServletResponse()
        val chain = MockFilterChain()

        filter.doFilter(request, response, chain)

        assertEquals(426, response.status)
        val body = objectMapper.readTree(response.contentAsString)
        assertEquals("Please update the app to the latest version to continue", body["message"].asText())
        assertEquals("1.4.31", body["minVersion"].asText())
    }

    @Test
    fun `adults version equal or higher than min passes through`() {
        val equalRequest = MockHttpServletRequest("GET", "/api/v1/exams").apply {
            addHeader(AppVersionFilter.HEADER_APP_TYPE, "ADULTS")
            addHeader(AppVersionFilter.HEADER_APP_VERSION, "1.4.31")
        }
        val higherRequest = MockHttpServletRequest("GET", "/api/v1/exams").apply {
            addHeader(AppVersionFilter.HEADER_APP_TYPE, "ADULTS")
            addHeader(AppVersionFilter.HEADER_APP_VERSION, "1.5.0")
        }
        val equalChain = MockFilterChain()
        val higherChain = MockFilterChain()

        filter.doFilter(equalRequest, MockHttpServletResponse(), equalChain)
        filter.doFilter(higherRequest, MockHttpServletResponse(), higherChain)

        assertTrue(equalChain.request != null)
        assertTrue(higherChain.request != null)
    }

    @Test
    fun `kids version is validated independently from adults min version`() {
        val kidsAllowed = MockHttpServletRequest("GET", "/api/v1/exams").apply {
            addHeader(AppVersionFilter.HEADER_APP_TYPE, "KIDS")
            addHeader(AppVersionFilter.HEADER_APP_VERSION, "1.2.5")
        }
        val kidsBlocked = MockHttpServletRequest("GET", "/api/v1/exams").apply {
            addHeader(AppVersionFilter.HEADER_APP_TYPE, "KIDS")
            addHeader(AppVersionFilter.HEADER_APP_VERSION, "1.1.9")
        }
        val allowedChain = MockFilterChain()
        val blockedResponse = MockHttpServletResponse()
        val blockedChain = MockFilterChain()

        filter.doFilter(kidsAllowed, MockHttpServletResponse(), allowedChain)
        filter.doFilter(kidsBlocked, blockedResponse, blockedChain)

        assertTrue(allowedChain.request != null)
        assertEquals(426, blockedResponse.status)
        val body = objectMapper.readTree(blockedResponse.contentAsString)
        assertEquals("1.2.0", body["minVersion"].asText())
    }
}
