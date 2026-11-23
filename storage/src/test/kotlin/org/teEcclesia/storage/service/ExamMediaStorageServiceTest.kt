package org.teEcclesia.storage.service

import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.mock.web.MockMultipartFile
import org.teEcclesia.storage.config.StorageProperties
import org.teEcclesia.storage.exception.InvalidImageException
import software.amazon.awssdk.core.sync.RequestBody
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.model.PutObjectRequest
import software.amazon.awssdk.services.s3.model.PutObjectResponse

class ExamMediaStorageServiceTest {

    private lateinit var s3Client: S3Client
    private lateinit var storageProperties: StorageProperties
    private lateinit var service: ExamMediaStorageService

    @BeforeEach
    fun setUp() {
        s3Client = mockk()
        storageProperties = StorageProperties(
            key = "k",
            secret = "s",
            endpoint = "https://s3.example.test",
            bucket = "test-bucket",
            cdnEndpoint = "https://cdn.example.test"
        )
        service = ExamMediaStorageService(s3Client, storageProperties)
    }

    @Test
    fun `uploadExamMedia uploads question image and returns StoredExamMedia`() {
        val file = MockMultipartFile("file", "hint.png", "image/png", byteArrayOf(1, 2, 3, 4))
        val requestSlot = slot<PutObjectRequest>()
        every { s3Client.putObject(capture(requestSlot), any<RequestBody>()) } returns PutObjectResponse.builder().build()

        val result = service.uploadExamMedia(file, ExamMediaCategory.QUESTION_IMAGE, "exams/media", "q-1")

        assertThat(result.relativePath).isEqualTo("exams/media/q-1.png")
        assertThat(result.mimeType).isEqualTo("image/png")
        assertThat(result.fileName).isEqualTo("hint.png")
        assertThat(result.sizeBytes).isEqualTo(4L)
        assertThat(requestSlot.captured.key()).isEqualTo("exams/media/q-1.png")
        assertThat(requestSlot.captured.acl().toString()).isEqualTo("public-read")
    }

    @Test
    fun `uploadExamMedia uploads audio recording with m4a extension`() {
        val file = MockMultipartFile("file", "rec.m4a", "audio/mp4", byteArrayOf(1, 2, 3))
        every { s3Client.putObject(any<PutObjectRequest>(), any<RequestBody>()) } returns PutObjectResponse.builder().build()

        val result = service.uploadExamMedia(file, ExamMediaCategory.STUDENT_AUDIO, "exams/5/submissions/u1", "a-1")

        assertThat(result.relativePath).isEqualTo("exams/5/submissions/u1/a-1.m4a")
        assertThat(result.mimeType).isEqualTo("audio/mp4")
    }

    @Test
    fun `uploadExamMedia rejects pdf in QUESTION_IMAGE category`() {
        val file = MockMultipartFile("file", "doc.pdf", "application/pdf", byteArrayOf(1, 2, 3))

        assertThrows<InvalidImageException> {
            service.uploadExamMedia(file, ExamMediaCategory.QUESTION_IMAGE, "exams/media", "q-1")
        }
    }

    @Test
    fun `uploadExamMedia rejects empty file`() {
        val file = MockMultipartFile("file", "empty.jpg", "image/jpeg", ByteArray(0))

        assertThrows<IllegalArgumentException> {
            service.uploadExamMedia(file, ExamMediaCategory.QUESTION_IMAGE, "exams/media", "q-1")
        }
    }

    @Test
    fun `toPublicUrl resolves relative path with cdnEndpoint`() {
        assertThat(service.toPublicUrl("exams/media/q-1.png")).isEqualTo("https://cdn.example.test/exams/media/q-1.png")
        assertThat(service.toPublicUrl("https://other.cdn/x.png")).isEqualTo("https://other.cdn/x.png")
        assertThat(service.toPublicUrl(null)).isNull()
    }
}
