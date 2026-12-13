package org.teEcclesia.materials.api.dto.response

data class TopicProgressResponse(
    val topicId: Long?,
    val topicName: String?,
    val totalCount: Int,
    val studiedCount: Int,
    val progressPercent: Double
)
