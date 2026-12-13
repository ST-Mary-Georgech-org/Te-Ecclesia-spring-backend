package org.teEcclesia.materials.repository.projection

import java.time.Instant

interface StudentMaterialRowProjection {
    fun getId(): Long
    fun getTitle(): String
    fun getDescription(): String?
    fun getLevelId(): Long
    fun getLevelName(): String
    fun getTopicId(): Long?
    fun getTopicName(): String?
    fun getLessonId(): Long?
    fun getLessonName(): String?
    fun getLinkedExamId(): Long?
    fun getLinkedExamTitle(): String?
    fun getPinnedByAdmin(): Boolean
    fun getPublishedAt(): Instant?
    fun getStudiedAt(): Instant?
    fun getBookmarkedAt(): Instant?
    fun getOpenCount(): Int?
}
