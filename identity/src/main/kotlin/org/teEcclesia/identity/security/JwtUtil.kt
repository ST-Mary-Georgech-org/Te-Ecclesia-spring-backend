package org.teEcclesia.identity.security

import io.jsonwebtoken.Claims
import io.jsonwebtoken.Jwts
import io.jsonwebtoken.security.Keys
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import org.teEcclesia.client.TokenProvider
import java.time.Duration
import java.util.Base64
import java.util.Date
import java.util.List as JavaList
import java.util.UUID
import javax.crypto.SecretKey

@Component
class JwtUtil(
    @Value("\${jwt.secret-key}") private val secret: String
) : TokenProvider {

    private val secretKey: SecretKey by lazy {
        Keys.hmacShaKeyFor(Base64.getDecoder().decode(secret))
    }
    private val accessExpiration = Duration.ofMinutes(30)
    private val refreshExpiration = Duration.ofDays(14)

    // ================== Generate ==================

    private fun createToken(id: UUID, expirationTimeMillis: Long, type: String): String {
        return Jwts.builder()
            .setSubject(id.toString())
            .claim("type", type)
            .setIssuedAt(Date(System.currentTimeMillis()))
            .setExpiration(Date(System.currentTimeMillis() + expirationTimeMillis))
            .signWith(secretKey)
            .compact()
    }

    override fun generateAccessToken(id: UUID): String {
        return generateAccessToken(id = id, roles = emptyList())
    }

    fun generateAccessToken(id: UUID, roles: Collection<String>): String {
        val now = Date(System.currentTimeMillis())
        val expiry = Date(now.time + accessExpiration.toMillis())
        return Jwts.builder()
            .setSubject(id.toString())
            .claim("type", "access")
            .claim("roles", roles.toList())
            .setIssuedAt(now)
            .setExpiration(expiry)
            .signWith(secretKey)
            .compact()
    }

    fun generateRefreshToken(id: UUID): String {
        return createToken(id, refreshExpiration.toMillis(), "refresh")
    }

    fun generateRegistrationToken(id: UUID): String {
        return createToken(id, Duration.ofHours(2).toMillis(), "registration")
    }

    // ================== Parsing ==================

    fun parseClaimsOrThrow(token: String): Claims {
        return Jwts.parserBuilder()
            .setSigningKey(secretKey)
            .build()
            .parseClaimsJws(token)
            .body
    }

    private fun parseAllClaims(token: String) =
        try {
            parseClaimsOrThrow(token)
        } catch (e: Exception) {
            null
        }

    fun extractUserId(token: String): UUID? {
        val subject = parseAllClaims(token)?.subject ?: return null
        return try {
            UUID.fromString(subject)
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    fun extractRoles(token: String): Set<String> {
        val claims = parseAllClaims(token) ?: return emptySet()
        val rolesRaw = claims.get("roles", JavaList::class.java) ?: return emptySet()
        return rolesRaw.mapNotNull { it?.toString() }.toSet()
    }

    // ================== Validation ==================

    private fun isTokenExpired(claims: Claims): Boolean {
        return claims.expiration.before(Date())
    }

    private fun validateTokenInternal(token: String): Claims? {
        val claims = parseAllClaims(token) ?: return null
        if (isTokenExpired(claims)) return null
        return claims
    }

    fun validateAccessToken(token: String): Boolean {
        val claims = validateTokenInternal(token) ?: return false
        return claims["type"] == "access"
    }

    fun validateRefreshToken(token: String): Boolean {
        val claims = validateTokenInternal(token) ?: return false
        return claims["type"] == "refresh"
    }

    fun validateRegistrationToken(token: String): Boolean {
        val claims = validateTokenInternal(token) ?: return false
        return claims["type"] == "registration"
    }

    fun validateTokenForUser(token: String, userId: UUID): Boolean {
        val claims = validateTokenInternal(token) ?: return false
        return claims.subject == userId.toString()
    }

}

