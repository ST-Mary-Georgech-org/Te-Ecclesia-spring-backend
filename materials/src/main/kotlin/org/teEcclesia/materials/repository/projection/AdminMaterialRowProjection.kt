package org.teEcclesia.materials.repository.projection

import org.teEcclesia.materials.entity.enums.MaterialStatus
import java.time.Instant

interface AdminMaterialRowProjection {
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
    fun getStatus(): MaterialStatus
    fun getPinnedByAdmin(): Boolean
    fun getScheduledPublishAt(): Instant?
    fun getPublishedAt(): Instant?
    fun getArchivedAt(): Instant?
    fun getNotifyOnPublish(): Boolean
    fun getCreatedAt(): Instant
    fun getUpdatedAt(): Instant
}
