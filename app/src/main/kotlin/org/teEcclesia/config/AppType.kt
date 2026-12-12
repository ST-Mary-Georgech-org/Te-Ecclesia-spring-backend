package org.teEcclesia.config

enum class AppType {
    ADULTS,
    KIDS;

    companion object {
        fun fromHeader(value: String?): AppType? {
            val normalized = value?.trim()?.uppercase() ?: return null
            return entries.firstOrNull { it.name == normalized }
        }
    }
}
