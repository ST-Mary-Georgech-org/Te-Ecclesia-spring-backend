package org.teEcclesia.storage.service

import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.mock.web.MockMultipartFile
import org.teEcclesia.storage.config.StorageProperties
import org.teEcclesia.storage.exception.InvalidImageException
import org.teEcclesia.storage.exception.UnknownErrorException
import software.amazon.awssdk.core.sync.RequestBody
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.model.PutObjectRequest
import software.amazon.awssdk.services.s3.model.PutObjectResponse

class ExamMediaStorageServiceTest {

    private val s3Client = mockk<S3Client>()
    private val properties = StorageProperties(
        key = "key",
        secret = "secret",
        endpoint = "https://s3.example.com",
        bucket = "te-ecclesia-bucket",
        cdnEndpoint = "https://cdn.example.com"
    )
    private val service = ExamMediaStorageService(s3Client, properties)

    @Test
    fun `uploadExamMedia streams via InputStream and returns StoredExamMedia`() {
        val requestSlot = slot<PutObjectRequest>()
        every { s3Client.putObject(capture(requestSlot), any<RequestBody>()) } returns PutObjectResponse.builder().build()

        val content = "pdf-bytes".toByteArray()
        val file = MockMultipartFile("file", "answer.pdf", "application/pdf", content)

        val result = service.uploadExamMedia(
            file = file,
            category = ExamMediaCategory.STUDENT_FILE,
            folderName = "exams/10/submissions/user-1",
            fileName = "q-5-abc"
        )

        assertThat(result.relativePath).isEqualTo("exams/10/submissions/user-1/q-5-abc.pdf")
        assertThat(result.fileName).isEqualTo("answer.pdf")
        assertThat(result.mimeType).isEqualTo("application/pdf")
        assertThat(result.sizeBytes).isEqualTo(content.size.toLong())
        assertThat(requestSlot.captured.bucket()).isEqualTo("te-ecclesia-bucket")
        assertThat(requestSlot.captured.key()).isEqualTo("exams/10/submissions/user-1/q-5-abc.pdf")
        assertThat(requestSlot.captured.contentType()).isEqualTo("application/pdf")
        verify(exactly = 1) { s3Client.putObject(any<PutObjectRequest>(), any<RequestBody>()) }
    }

    @Test
    fun `uploadExamMedia avoids leading slash when folderName is empty`() {
        val requestSlot = slot<PutObjectRequest>()
        every { s3Client.putObject(capture(requestSlot), any<RequestBody>()) } returns PutObjectResponse.builder().build()

        val file = MockMultipartFile("file", "photo.jpeg", "image/jpeg", byteArrayOf(1, 2, 3))

        val result = service.uploadExamMedia(
            file = file,
            category = ExamMediaCategory.QUESTION_IMAGE,
            folderName = " / ",
            fileName = "img-1"
        )

        assertThat(result.relativePath).isEqualTo("img-1.jpg")
        assertThat(requestSlot.captured.key()).isEqualTo("img-1.jpg")
    }

    @Test
    fun `uploadExamMedia enforces allowedExtensionsOverride and passes real extension to InvalidImageException`() {
        val file = MockMultipartFile("file", "photo.png", "image/png", byteArrayOf(1, 2, 3))

        val ex = assertThrows<InvalidImageException> {
            service.uploadExamMedia(
                file = file,
                category = ExamMediaCategory.STUDENT_FILE,
                folderName = "exams/1/submissions/u",
                fileName = "q-1-a",
                allowedExtensionsOverride = setOf("pdf")
            )
        }

        assertThat(ex.extension).isEqualTo("png")
    }

    @Test
    fun `uploadExamMedia rejects spoofed Content-Type mismatched with extension`() {
        val file = MockMultipartFile("file", "evil.jpg", "text/html", "<html></html>".toByteArray())

        val ex = assertThrows<InvalidImageException> {
            service.uploadExamMedia(
                file = file,
                category = ExamMediaCategory.QUESTION_IMAGE,
                folderName = "exams/questions",
                fileName = "q-1"
            )
        }

        assertThat(ex.extension).isEqualTo("text/html")
    }

    @Test
    fun `uploadExamMedia rejects valid extension with different known mime type`() {
        val file = MockMultipartFile("file", "fake.jpg", "application/pdf", byteArrayOf(1, 2, 3))

        val ex = assertThrows<InvalidImageException> {
            service.uploadExamMedia(
                file = file,
                category = ExamMediaCategory.STUDENT_FILE,
                folderName = "exams/1",
                fileName = "q-1"
            )
        }

        assertThat(ex.extension).isEqualTo("application/pdf")
    }

    @Test
    fun `uploadExamMedia allows octet-stream content type when filename extension is valid`() {
        every { s3Client.putObject(any<PutObjectRequest>(), any<RequestBody>()) } returns PutObjectResponse.builder().build()

        val file = MockMultipartFile("file", "notes.docx", "application/octet-stream", byteArrayOf(1, 2, 3))

        val result = service.uploadExamMedia(
            file = file,
            category = ExamMediaCategory.STUDENT_FILE,
            folderName = "exams/1",
            fileName = "q-1"
        )

        assertThat(result.relativePath).isEqualTo("exams/1/q-1.docx")
        assertThat(result.mimeType).isEqualTo("application/vnd.openxmlformats-officedocument.wordprocessingml.document")
    }

    @Test
    fun `uploadExamMedia rejects path traversal in fileName and folderName`() {
        val file = MockMultipartFile("file", "a.pdf", "application/pdf", byteArrayOf(1))

        assertThrows<IllegalArgumentException> {
            service.uploadExamMedia(file, ExamMediaCategory.STUDENT_FILE, "exams/1", "../hack")
        }
        assertThrows<IllegalArgumentException> {
            service.uploadExamMedia(file, ExamMediaCategory.STUDENT_FILE, "exams/1", "sub/file")
        }
        assertThrows<IllegalArgumentException> {
            service.uploadExamMedia(file, ExamMediaCategory.STUDENT_FILE, "exams/../etc", "file")
        }
    }

    @Test
    fun `uploadExamMedia wraps S3 error in UnknownErrorException without leaking internal message`() {
        every { s3Client.putObject(any<PutObjectRequest>(), any<RequestBody>()) } throws RuntimeException("S3 internal secret error")

        val file = MockMultipartFile("file", "a.pdf", "application/pdf", byteArrayOf(1, 2, 3))

        val ex = assertThrows<UnknownErrorException> {
            service.uploadExamMedia(file, ExamMediaCategory.STUDENT_FILE, "exams/1", "q-1")
        }

        assertThat(ex.message).isEqualTo("error.storage.upload_failed")
        assertThat(ex.cause).isInstanceOf(RuntimeException::class.java)
    }

    @Test
    fun `uploadExamMedia rejects empty and oversized files`() {
        val emptyFile = MockMultipartFile("file", "a.pdf", "application/pdf", ByteArray(0))
        assertThrows<IllegalArgumentException> {
            service.uploadExamMedia(emptyFile, ExamMediaCategory.STUDENT_FILE, "exams/1", "q-1")
        }

        val oversized = ByteArray((ExamMediaCategory.QUESTION_IMAGE.maxBytes + 1L).toInt())
        val bigFile = MockMultipartFile("file", "big.jpg", "image/jpeg", oversized)
        assertThrows<IllegalArgumentException> {
            service.uploadExamMedia(bigFile, ExamMediaCategory.QUESTION_IMAGE, "exams/1", "q-1")
        }
    }
}
