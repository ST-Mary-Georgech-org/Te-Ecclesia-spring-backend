package org.teEcclesia.exams

import org.springframework.boot.SpringBootConfiguration
import org.springframework.boot.autoconfigure.EnableAutoConfiguration
import org.springframework.boot.persistence.autoconfigure.EntityScan
import org.springframework.context.annotation.Bean
import org.springframework.data.jpa.repository.config.EnableJpaRepositories
import org.teEcclesia.exams.repository.ExamQuestionRepository
import org.teEcclesia.exams.repository.ExamRepository
import org.teEcclesia.exams.service.AdminExamService
import org.teEcclesia.identity.repository.DeaconsSchoolLevelRepository
import org.teEcclesia.identity.repository.DeaconsSchoolYearRepository
import org.teEcclesia.identity.repository.UserRepository

@SpringBootConfiguration
@EnableAutoConfiguration
@EntityScan(basePackages = ["org.teEcclesia.exams.entity", "org.teEcclesia.identity.entity"])
@EnableJpaRepositories(basePackages = ["org.teEcclesia.exams.repository", "org.teEcclesia.identity.repository"])
class ExamsTestApplication {

    @Bean
    fun adminExamService(
        examRepository: ExamRepository,
        examQuestionRepository: ExamQuestionRepository,
        levelRepository: DeaconsSchoolLevelRepository,
        yearRepository: DeaconsSchoolYearRepository,
        userRepository: UserRepository
    ): AdminExamService {
        return AdminExamService(
            examRepository = examRepository,
            examQuestionRepository = examQuestionRepository,
            levelRepository = levelRepository,
            yearRepository = yearRepository,
            userRepository = userRepository
        )
    }
}
