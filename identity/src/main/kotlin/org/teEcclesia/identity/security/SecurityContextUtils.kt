package org.teEcclesia.identity.security

import org.springframework.security.core.context.SecurityContextHolder
import org.teEcclesia.identity.entity.enums.UserRole

object SecurityContextUtils {
    fun getCurrentUserRole(): UserRole? {
        val authorities = SecurityContextHolder.getContext().authentication?.authorities ?: return null
        for (authority in authorities) {
            val raw = authority.authority ?: continue
            val roleName = raw.removePrefix("ROLE_").trim().uppercase()
            val parsed = UserRole.entries.firstOrNull { it.name == roleName }
            if (parsed != null) return parsed
        }
        return null
    }
}
