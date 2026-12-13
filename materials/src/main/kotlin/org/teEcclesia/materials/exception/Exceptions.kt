package org.teEcclesia.materials.exception

import org.teEcclesia.identity.exception.ResourceNotFoundException

class MaterialNotFoundException(
    message: String = "error.materials.not_found"
) : ResourceNotFoundException(message)

class MaterialAttachmentNotFoundException(
    message: String = "error.materials.attachment_not_found"
) : ResourceNotFoundException(message)

class MaterialStorageQuotaExceededException(
    message: String = "error.materials.storage_quota_exceeded"
) : RuntimeException(message)

class MaterialValidationException(
    message: String
) : RuntimeException(message)
