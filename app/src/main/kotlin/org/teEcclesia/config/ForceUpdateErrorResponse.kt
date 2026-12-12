package org.teEcclesia.config

data class ForceUpdateErrorResponse(
    val status: Int,
    val message: String,
    val minVersion: String
)
