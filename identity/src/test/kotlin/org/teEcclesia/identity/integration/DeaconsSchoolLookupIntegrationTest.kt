package org.teEcclesia.identity.integration

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.data.domain.PageRequest
import org.springframework.test.context.ActiveProfiles
import org.teEcclesia.identity.IdentityTestApplication
import org.teEcclesia.identity.api.dto.request.DeaconsSchoolLevelRequest
import org.teEcclesia.identity.api.dto.request.DeaconsSchoolYearRequest
import org.teEcclesia.identity.repository.DeaconsSchoolLevelRepository
import org.teEcclesia.identity.repository.DeaconsSchoolYearRepository
import org.teEcclesia.identity.service.LookupService
import org.teEcclesia.identity.service.ManageLookupService

@SpringBootTest(classes = [IdentityTestApplication::class])
@ActiveProfiles("test")
class DeaconsSchoolLookupIntegrationTest {

    @Autowired
    private lateinit var lookupService: LookupService

    @Autowired
    private lateinit var manageLookupService: ManageLookupService

    @Autowired
    private lateinit var deaconsSchoolLevelRepository: DeaconsSchoolLevelRepository

    @Autowired
    private lateinit var deaconsSchoolYearRepository: DeaconsSchoolYearRepository

    @BeforeEach
    fun setUp() {
        deaconsSchoolLevelRepository.deleteAll()
        deaconsSchoolYearRepository.deleteAll()
    }

    @Test
    fun `should create, search, update, and delete deacons school level`() {
        val created = manageLookupService.createDeaconsSchoolLevel(DeaconsSchoolLevelRequest("المستوى الأول"))
        assertThat(created.name).isEqualTo("المستوى الأول")

        val searchResult = lookupService.getDeaconsSchoolLevels("الأول", PageRequest.of(0, 10))
        assertThat(searchResult.content).hasSize(1)
        assertThat(searchResult.content[0].name).isEqualTo("المستوى الأول")

        val updated = manageLookupService.updateDeaconsSchoolLevel(created.id, DeaconsSchoolLevelRequest("المستوى المتقدم"))
        assertThat(updated.name).isEqualTo("المستوى المتقدم")

        manageLookupService.deleteDeaconsSchoolLevel(created.id)
        val afterDelete = lookupService.getDeaconsSchoolLevels(null, PageRequest.of(0, 10))
        assertThat(afterDelete.content).isEmpty()
    }

    @Test
    fun `should create, search, update, and delete deacons school year`() {
        val created = manageLookupService.createDeaconsSchoolYear(DeaconsSchoolYearRequest("السنة الأولى"))
        assertThat(created.name).isEqualTo("السنة الأولى")

        val searchResult = lookupService.getDeaconsSchoolYears("الأولى", PageRequest.of(0, 10))
        assertThat(searchResult.content).hasSize(1)
        assertThat(searchResult.content[0].name).isEqualTo("السنة الأولى")

        val updated = manageLookupService.updateDeaconsSchoolYear(created.id, DeaconsSchoolYearRequest("السنة الثانية"))
        assertThat(updated.name).isEqualTo("السنة الثانية")

        manageLookupService.deleteDeaconsSchoolYear(created.id)
        val afterDelete = lookupService.getDeaconsSchoolYears(null, PageRequest.of(0, 10))
        assertThat(afterDelete.content).isEmpty()
    }
}
