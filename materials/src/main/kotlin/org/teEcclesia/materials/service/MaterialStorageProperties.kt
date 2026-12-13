package org.teEcclesia.materials.service

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties(prefix = "materials.storage")
data class MaterialStorageProperties(
    val maxBytes: Long = 7_516_192_768L,
    val warningThresholdPercent: Int = 80
)
