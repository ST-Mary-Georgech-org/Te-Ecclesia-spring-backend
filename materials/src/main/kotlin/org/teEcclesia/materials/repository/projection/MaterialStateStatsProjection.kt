package org.teEcclesia.materials.repository.projection

interface MaterialStateStatsProjection {
    fun getUniqueViewers(): Long
    fun getTotalOpens(): Long
    fun getUniqueDownloaders(): Long
    fun getTotalDownloads(): Long
    fun getTotalLinkClicks(): Long
    fun getStudiedCount(): Long
}
