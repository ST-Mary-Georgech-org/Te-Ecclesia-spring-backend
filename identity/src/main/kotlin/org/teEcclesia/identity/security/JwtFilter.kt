package org.teEcclesia.identity.security

import io.jsonwebtoken.ExpiredJwtException
import io.jsonwebtoken.JwtException
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource
import org.springframework.stereotype.Component
import org.springframework.util.AntPathMatcher
import org.springframework.web.filter.OncePerRequestFilter
import org.teEcclesia.identity.security.handler.AuthErrorResponder
import java.util.List as JavaList
import java.util.UUID

@Component
class JwtFilter(
    private val jwtUtil: JwtUtil,
    private val authErrorResponder: AuthErrorResponder
) : OncePerRequestFilter() {

    val pathsToSkip = listOf(
        "/api/v1/identity/auth/signup",
        "/api/v1/identity/auth/priests",
        "/api/v1/identity/auth/search-parents",
        "/api/v1/identity/auth/search-makhdooms",
        "/api/v1/lookups/**",
        "/api/v1/identity/auth/login",
        "/api/v1/identity/auth/refresh",
        "/api/v1/identity/auth/refresh-registration",
        "/api/v1/identity/auth/forgot-password",
        "/api/v1/identity/auth/reset-password",
        "/api/v1/identity/auth/verify-otp",
        "/api/v1/identity/auth/resend-otp",
        "/api/v1/identity/auth/whatsapp/status",
        "/api/v1/internal/**",
        "/v3/api-docs",
        "/v3/api-docs/**",
        "/swagger-ui/**",
        "/swagger-ui.html",
        "/error",
        "/"
    )

    override fun shouldNotFilter(request: HttpServletRequest): Boolean {
        val path = request.servletPath ?: return false
        val matcher = AntPathMatcher()
        if (matcher.match("/api/v1/identity/auth/logout", path)) return false
        return pathsToSkip.any { matcher.match(it, path) }
    }

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain
    ) {
        val authHeader = request.getHeader("Authorization")

        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            filterChain.doFilter(request, response)
            return
        }

        val token = authHeader.substring(7).trim()

        try {
            val claims = jwtUtil.parseClaimsOrThrow(token)
            val tokenType = claims.get("type", String::class.java)
            val userId = try {
                UUID.fromString(claims.subject)
            } catch (_: IllegalArgumentException) {
                authErrorResponder.handleInvalidToken(response)
                return
            }

            if (tokenType == "registration") {
                val path = request.servletPath ?: ""
                val isRegistrationAllowedPath = path.startsWith("/api/v1/identity/auth/complete-profile") ||
                    path.startsWith("/api/v1/identity/auth/verify-phone") ||
                    path.startsWith("/api/v1/identity/auth/verify-email") ||
                    path.startsWith("/api/v1/identity/auth/whatsapp") ||
                    path.startsWith("/api/v1/identity/auth/me") ||
                    path.startsWith("/api/v1/identity/auth/priests") ||
                    path.startsWith("/api/v1/identity/auth/search-parents") ||
                    path.startsWith("/api/v1/identity/auth/search-makhdooms") ||
                    path.startsWith("/api/v1/identity/auth/upgrade-registration-token") ||
                    path.startsWith("/api/v1/identity/auth/device-token") ||
                    path.startsWith("/api/v1/lookups")

                if (!isRegistrationAllowedPath) {
                    throw IllegalStateException("error.auth.registration_token_not_allowed")
                }

                if (SecurityContextHolder.getContext().authentication == null) {
                    val authToken = UsernamePasswordAuthenticationToken(userId, null, emptyList())
                    authToken.details = WebAuthenticationDetailsSource().buildDetails(request)
                    SecurityContextHolder.getContext().authentication = authToken
                }
            } else if (tokenType == "access") {
                if (SecurityContextHolder.getContext().authentication == null) {
                    val rolesRaw = claims.get("roles", JavaList::class.java)
                    val roles = rolesRaw?.mapNotNull { it?.toString() }?.toSet() ?: emptySet()

                    val authorities = roles.map { role ->
                        val clean = role.trim().uppercase()
                        val roleName = if (clean.startsWith("ROLE_")) clean else "ROLE_$clean"
                        SimpleGrantedAuthority(roleName)
                    }

                    val authToken = UsernamePasswordAuthenticationToken(userId, null, authorities)
                    authToken.details = WebAuthenticationDetailsSource().buildDetails(request)
                    SecurityContextHolder.getContext().authentication = authToken
                }
            } else {
                authErrorResponder.handleInvalidToken(response)
                return
            }

            filterChain.doFilter(request, response)
        } catch (_: ExpiredJwtException) {
            authErrorResponder.handleJwtExpired(response)
        } catch (_: JwtException) {
            authErrorResponder.handleInvalidToken(response)
        } catch (e: Exception) {
            logger.info("Error processing JWT: ${e.message}")
            authErrorResponder.handleGeneralAuthError(response, e.message)
        }
    }
}