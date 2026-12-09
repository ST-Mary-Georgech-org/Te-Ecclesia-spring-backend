package org.teEcclesia.i18n

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.extension
import kotlin.io.path.isRegularFile
import kotlin.io.path.readLines
import kotlin.io.path.readText

class I18nMessagesIntegrityTest {

    @Test
    fun `all messages properties files have no duplicate keys`() {
        val resourcesDir = resolveResourcesDir()
        MESSAGE_FILES.forEach { fileName ->
            val keys = readRawKeys(resourcesDir.resolve(fileName))
            val duplicates = keys.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
            assertTrue(duplicates.isEmpty(), "Duplicate keys in $fileName: $duplicates")
        }
    }

    @Test
    fun `all locale properties files have identical key sets`() {
        val resourcesDir = resolveResourcesDir()
        val baseKeys = readRawKeys(resourcesDir.resolve(BASE_FILE)).toSet()
        MESSAGE_FILES.filter { it != BASE_FILE }.forEach { fileName ->
            val localeKeys = readRawKeys(resourcesDir.resolve(fileName)).toSet()
            val missing = baseKeys - localeKeys
            val extra = localeKeys - baseKeys
            assertEquals(
                emptySet<String>(),
                missing,
                "Keys missing from $fileName compared to $BASE_FILE: $missing"
            )
            assertEquals(
                emptySet<String>(),
                extra,
                "Extra keys in $fileName compared to $BASE_FILE: $extra"
            )
        }
    }

    @Test
    fun `all backend referenced keys exist and no keys are unused`() {
        val backendRoot = resolveBackendRoot()
        val resourcesDir = resolveResourcesDir()
        val definedKeys = readRawKeys(resourcesDir.resolve(BASE_FILE)).toSet()
        val usedKeys = scanUsedKeys(backendRoot)

        val missingKeys = usedKeys - definedKeys
        assertTrue(
            missingKeys.isEmpty(),
            "Keys referenced in backend Kotlin sources but missing from $BASE_FILE: $missingKeys"
        )

        val unusedKeys = definedKeys - usedKeys - FRAMEWORK_KEYS
        assertTrue(
            unusedKeys.isEmpty(),
            "Unused keys in $BASE_FILE (not referenced in any backend Kotlin source): $unusedKeys"
        )
    }

    private fun resolveBackendRoot(): Path {
        val cwd = Path.of("").toAbsolutePath().normalize()
        return if (Files.exists(cwd.resolve("i18n/src/main/resources/$BASE_FILE"))) {
            cwd
        } else {
            cwd.parent
        }
    }

    private fun resolveResourcesDir(): Path {
        return resolveBackendRoot().resolve("i18n/src/main/resources")
    }

    private fun readRawKeys(file: Path): List<String> {
        return file.readLines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") && it.contains("=") }
            .map { it.substringBefore("=").trim() }
    }

    private fun scanUsedKeys(backendRoot: Path): Set<String> {
        val used = mutableSetOf<String>()
        Files.list(backendRoot).use { entries ->
            entries.forEach { moduleDir ->
                val mainKotlin = moduleDir.resolve("src/main/kotlin")
                if (Files.isDirectory(mainKotlin)) {
                    Files.walk(mainKotlin).use { files ->
                        files.filter { it.isRegularFile() && it.extension == "kt" }
                            .forEach { ktFile ->
                                val content = ktFile.readText()
                                KEY_REGEX.findAll(content).forEach { match ->
                                    used.add(match.groupValues[1])
                                }
                            }
                    }
                }
            }
        }
        return used
    }

    private companion object {
        const val BASE_FILE = "messages.properties"
        val MESSAGE_FILES = listOf(
            "messages.properties",
            "messages_ar.properties",
            "messages_en.properties"
        )
        val KEY_REGEX = Regex("""["{]((?:error|validation|warning)\.[a-z0-9_.]+)["}]""")
        val FRAMEWORK_KEYS = setOf(
            "jakarta.validation.constraints.NotBlank.message",
            "jakarta.validation.constraints.NotEmpty.message",
            "jakarta.validation.constraints.NotNull.message",
            "jakarta.validation.constraints.Size.message",
            "jakarta.validation.constraints.Email.message",
            "jakarta.validation.constraints.Pattern.message"
        )
    }
}
