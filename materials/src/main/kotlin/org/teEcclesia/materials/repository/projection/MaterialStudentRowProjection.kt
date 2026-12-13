package org.teEcclesia.materials.repository.projection

import java.time.Instant
import java.util.UUID

interface MaterialStudentRowProjection {
    fun getUserId(): UUID
    fun getCode(): String?
    fun getDisplayName(): String
    fun getFirstName(): String
    fun getSecondName(): String
    fun getThirdName(): String
    fun getLastName(): String
    fun getImageUrl(): String?
    fun getYearId(): Long?
    fun getYearName(): String?
    fun getFirstOpenedAt(): Instant?
    fun getLastOpenedAt(): Instant?
    fun getOpenCount(): Int?
    fun getDownloadCount(): Int?
    fun getLinkClickCount(): Int?
    fun getStudiedAt(): Instant?
    fun getBookmarkedAt(): Instant?
}
