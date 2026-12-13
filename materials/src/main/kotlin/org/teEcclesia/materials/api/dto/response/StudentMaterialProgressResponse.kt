package org.teEcclesia.materials.api.dto.response

data class StudentMaterialProgressResponse(
    val totalMaterials: Int,
    val studiedMaterials: Int,
    val progressPercent: Double,
    val topics: List<TopicProgressResponse>
)
