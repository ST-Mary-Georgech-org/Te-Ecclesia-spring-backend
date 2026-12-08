package org.teEcclesia.exams

import io.mockk.every
import io.mockk.mockk
import org.teEcclesia.storage.service.ExamMediaStorageService

object ExamMediaTestHelper {
    fun mockStorageService(cdnEndpoint: String = "http://localhost:9000/cdn"): ExamMediaStorageService {
        val mock = mockk<ExamMediaStorageService>()
        every { mock.toPublicUrl(any()) } answers {
            val raw = firstArg<String?>()?.trim()?.takeIf { it.isNotEmpty() }
            when {
                raw == null -> null
                raw.startsWith("http://") || raw.startsWith("https://") -> raw
                else -> "${cdnEndpoint.trimEnd('/')}/${raw.trimStart('/')}"
            }
        }
        every { mock.toRelativePath(any()) } answers {
            val raw = firstArg<String?>()?.trim()?.takeIf { it.isNotEmpty() }
            val base = cdnEndpoint.trimEnd('/')
            when {
                raw == null -> null
                raw.startsWith("$base/") -> raw.removePrefix("$base/")
                else -> raw.trimStart('/')
            }
        }
        return mock
    }
}
