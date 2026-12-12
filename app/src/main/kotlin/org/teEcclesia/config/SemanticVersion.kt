package org.teEcclesia.config

data class SemanticVersion(
    val major: Int,
    val minor: Int,
    val patch: Int
) : Comparable<SemanticVersion> {

    override fun compareTo(other: SemanticVersion): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        return patch.compareTo(other.patch)
    }

    companion object {
        fun parse(raw: String?): SemanticVersion? {
            val cleaned = raw?.trim()?.substringBefore('-')?.trim().orEmpty()
            if (cleaned.isEmpty()) return null
            val parts = cleaned.split('.')
            if (parts.isEmpty() || parts.size > 3) return null
            val numbers = parts.map { part ->
                val value = part.toIntOrNull() ?: return null
                if (value < 0) return null
                value
            }
            return SemanticVersion(
                major = numbers[0],
                minor = numbers.getOrElse(1) { 0 },
                patch = numbers.getOrElse(2) { 0 }
            )
        }
    }
}
