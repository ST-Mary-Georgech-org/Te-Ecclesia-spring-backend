package org.teEcclesia.exams

import io.mockk.mockk
import org.springframework.boot.SpringBootConfiguration
import org.springframework.boot.autoconfigure.EnableAutoConfiguration
import org.springframework.boot.persistence.autoconfigure.EntityScan
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.ComponentScan
import org.springframework.data.jpa.repository.config.EnableJpaRepositories
import org.teEcclesia.events.publisher.TeEcclesiaEventPublisher
import org.teEcclesia.storage.service.ExamMediaStorageService

@SpringBootConfiguration
@EnableAutoConfiguration
@EntityScan(basePackages = ["org.teEcclesia.exams.entity", "org.teEcclesia.identity.entity", "org.teEcclesia.identity.attendance.entity"])
@EnableJpaRepositories(basePackages = ["org.teEcclesia.exams.repository", "org.teEcclesia.identity.repository", "org.teEcclesia.identity.attendance.repository"])
@ComponentScan(basePackages = ["org.teEcclesia.exams.engine", "org.teEcclesia.exams.service", "org.teEcclesia.i18n"])
class ExamsTestApplication {

    @Bean
    fun examMediaStorageService(): ExamMediaStorageService {
        return ExamMediaTestHelper.mockStorageService()
    }

    @Bean
    fun teEcclesiaEventPublisher(): TeEcclesiaEventPublisher {
        return mockk(relaxed = true)
    }
}
