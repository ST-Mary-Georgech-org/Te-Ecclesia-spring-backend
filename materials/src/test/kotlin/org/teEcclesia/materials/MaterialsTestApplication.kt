package org.teEcclesia.materials

import io.mockk.every
import io.mockk.mockk
import org.springframework.boot.SpringBootConfiguration
import org.springframework.boot.autoconfigure.EnableAutoConfiguration
import org.springframework.boot.persistence.autoconfigure.EntityScan
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.ComponentScan
import org.springframework.data.jpa.repository.config.EnableJpaRepositories
import org.springframework.scheduling.TaskScheduler
import org.teEcclesia.events.publisher.TeEcclesiaEventPublisher
import org.teEcclesia.storage.service.MaterialMediaStorageService

@SpringBootConfiguration
@EnableAutoConfiguration
@EntityScan(basePackages = ["org.teEcclesia.materials.entity", "org.teEcclesia.exams.entity", "org.teEcclesia.identity.entity", "org.teEcclesia.identity.attendance.entity"])
@EnableJpaRepositories(basePackages = ["org.teEcclesia.materials.repository", "org.teEcclesia.exams.repository", "org.teEcclesia.identity.repository", "org.teEcclesia.identity.attendance.repository"])
@ComponentScan(basePackages = ["org.teEcclesia.materials.service", "org.teEcclesia.i18n"])
class MaterialsTestApplication {

    @Bean
    fun materialMediaStorageService(): MaterialMediaStorageService {
        val mock = mockk<MaterialMediaStorageService>(relaxed = true)
        every { mock.toPublicUrl(any()) } answers {
            val path = firstArg<String?>()
            path?.let { "https://cdn.test/$it" }
        }
        return mock
    }

    @Bean
    fun teEcclesiaEventPublisher(): TeEcclesiaEventPublisher {
        return mockk(relaxed = true)
    }

    @Bean
    fun taskScheduler(): TaskScheduler {
        return mockk(relaxed = true)
    }
}
