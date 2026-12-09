package org.teEcclesia.app

import org.flywaydb.core.Flyway
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.TestPropertySource

@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(
    properties = [
        "spring.datasource.url=jdbc:h2:mem:flyway_schema_validation_test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.enabled=true"
    ]
)
class FlywaySchemaValidationTest {

    @Autowired
    private lateinit var flyway: Flyway

    @Test
    fun `flyway migrations V1 and V2 match Hibernate entities under ddl-auto validate`() {
        val versions = flyway.info().applied().map { it.version.version }
        assertTrue(versions.containsAll(listOf("1", "2")))
    }
}
