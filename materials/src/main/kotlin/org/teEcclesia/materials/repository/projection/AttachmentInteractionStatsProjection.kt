package org.teEcclesia.materials.repository.projection

interface AttachmentInteractionStatsProjection {
    fun getAttachmentId(): Long
    fun getUniqueViewers(): Long
    fun getTotalOpens(): Long
    fun getUniqueDownloaders(): Long
    fun getTotalDownloads(): Long
}
