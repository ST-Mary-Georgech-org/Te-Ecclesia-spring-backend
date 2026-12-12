package org.teEcclesia.config

import com.fasterxml.jackson.databind.ObjectMapper
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import org.springframework.web.servlet.LocaleResolver
import org.teEcclesia.i18n.I18nService

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
class AppVersionFilter(
    private val appVersionProperties: AppVersionProperties,
    private val i18nService: I18nService,
    private val localeResolver: LocaleResolver,
    private val objectMapper: ObjectMapper
) : OncePerRequestFilter() {

    override fun shouldNotFilter(request: HttpServletRequest): Boolean {
        val path = request.requestURI
        if (!path.startsWith("/api/")) return true
        return path.startsWith("/api/v1/internal/") ||
            path.startsWith("/v3/api-docs") ||
            path.startsWith("/swagger-ui") ||
            path == "/error"
    }

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain
    ) {
        val appTypeHeader = request.getHeader(HEADER_APP_TYPE)
        val appVersionHeader = request.getHeader(HEADER_APP_VERSION)

        if (appTypeHeader.isNullOrBlank() || appVersionHeader.isNullOrBlank()) {
            filterChain.doFilter(request, response)
            return
        }

        val appType = AppType.fromHeader(appTypeHeader)
        if (appType == null) {
            filterChain.doFilter(request, response)
            return
        }

        val minVersionRaw = appVersionProperties.minVersionFor(appType)
        val currentVersion = SemanticVersion.parse(appVersionHeader)
        val minVersion = SemanticVersion.parse(minVersionRaw)

        if (currentVersion == null || minVersion == null) {
            filterChain.doFilter(request, response)
            return
        }

        if (currentVersion < minVersion) {
            val locale = localeResolver.resolveLocale(request)
            val message = i18nService.getMessage(
                key = MESSAGE_KEY_UPDATE_REQUIRED,
                locale = locale,
                defaultMessage = DEFAULT_UPDATE_MESSAGE
            )
            val body = ForceUpdateErrorResponse(
                status = HttpStatus.UPGRADE_REQUIRED.value(),
                message = message,
                minVersion = minVersionRaw
            )
            response.status = HttpStatus.UPGRADE_REQUIRED.value()
            response.contentType = "application/json;charset=UTF-8"
            response.characterEncoding = "UTF-8"
            response.writer.write(objectMapper.writeValueAsString(body))
            return
        }

        filterChain.doFilter(request, response)
    }

    companion object {
        const val HEADER_APP_TYPE = "X-App-Type"
        const val HEADER_APP_VERSION = "X-App-Version"
        private const val MESSAGE_KEY_UPDATE_REQUIRED = "error.app.update_required"
        private const val DEFAULT_UPDATE_MESSAGE = "يرجى تحديث التطبيق إلى أحدث إصدار للمتابعة"
    }
}
