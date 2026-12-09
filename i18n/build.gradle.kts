import org.gradle.api.GradleException
import java.io.File

plugins {
    kotlin("jvm") version "2.2.21"
    kotlin("plugin.spring") version "2.2.21"
    id("org.springframework.boot") version "4.0.1"
    id("io.spring.dependency-management") version "1.1.7"
}

group = "org.teEcclesia"
version = "0.0.1-SNAPSHOT"

repositories {
    mavenCentral()
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.jetbrains.kotlin:kotlin-test-junit5")
}

val verifyI18nMessages = tasks.register("verifyI18nMessages") {
    group = "verification"
    description = "Verifies i18n message properties have no duplicates, missing keys, or unused keys."

    val backendRootDir = rootProject.projectDir
    val resourcesDir = file("src/main/resources")
    val messageFileNames = listOf(
        "messages.properties",
        "messages_ar.properties",
        "messages_en.properties"
    )
    val markerFile = layout.buildDirectory.file("i18n-verified.txt")

    inputs.files(messageFileNames.map { resourcesDir.resolve(it) })
    inputs.files(
        fileTree(backendRootDir) {
            include("*/src/main/kotlin/**/*.kt")
        }
    )
    outputs.file(markerFile)

    doLast {
        val baseFile = "messages.properties"
        val keyRegex = Regex("""["{]((?:error|validation|warning)\.[a-z0-9_.]+)["}]""")
        val frameworkKeys = setOf(
            "jakarta.validation.constraints.NotBlank.message",
            "jakarta.validation.constraints.NotEmpty.message",
            "jakarta.validation.constraints.NotNull.message",
            "jakarta.validation.constraints.Size.message",
            "jakarta.validation.constraints.Email.message",
            "jakarta.validation.constraints.Pattern.message"
        )

        fun readRawKeys(file: File): List<String> {
            return file.readLines()
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") && it.contains("=") }
                .map { it.substringBefore("=").trim() }
        }

        val keysByFile = messageFileNames.associateWith { fileName ->
            val target = resourcesDir.resolve(fileName)
            if (!target.exists()) {
                throw GradleException("Missing i18n properties file: ${target.absolutePath}")
            }
            val rawKeys = readRawKeys(target)
            val duplicates = rawKeys.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
            if (duplicates.isNotEmpty()) {
                throw GradleException("Duplicate i18n keys in $fileName: $duplicates")
            }
            rawKeys.toSet()
        }

        val baseKeys = keysByFile.getValue(baseFile)
        messageFileNames.filter { it != baseFile }.forEach { fileName ->
            val localeKeys = keysByFile.getValue(fileName)
            val missing = baseKeys - localeKeys
            val extra = localeKeys - baseKeys
            if (missing.isNotEmpty()) {
                throw GradleException("Keys missing from $fileName compared to $baseFile: $missing")
            }
            if (extra.isNotEmpty()) {
                throw GradleException("Extra keys in $fileName compared to $baseFile: $extra")
            }
        }

        val usedKeys = mutableSetOf<String>()
        backendRootDir.listFiles()
            ?.filter { it.isDirectory }
            ?.map { it.resolve("src/main/kotlin") }
            ?.filter { it.isDirectory }
            ?.forEach { kotlinDir ->
                kotlinDir.walkTopDown()
                    .filter { it.isFile && it.extension == "kt" }
                    .forEach { ktFile ->
                        keyRegex.findAll(ktFile.readText()).forEach { match ->
                            usedKeys.add(match.groupValues[1])
                        }
                    }
            }

        val missingKeys = usedKeys - baseKeys
        if (missingKeys.isNotEmpty()) {
            throw GradleException("i18n keys referenced in backend Kotlin sources but missing from $baseFile: $missingKeys")
        }

        val unusedKeys = baseKeys - usedKeys - frameworkKeys
        if (unusedKeys.isNotEmpty()) {
            throw GradleException("Unused i18n keys in $baseFile: $unusedKeys")
        }

        val marker = markerFile.get().asFile
        marker.parentFile.mkdirs()
        marker.writeText("verified=${baseKeys.size}")
    }
}

tasks.named("processResources") {
    dependsOn(verifyI18nMessages)
}

tasks.withType<Test> {
    useJUnitPlatform()
}

tasks.getByName<org.springframework.boot.gradle.tasks.bundling.BootJar>("bootJar") {
    enabled = false
}

tasks.getByName<Jar>("jar") {
    enabled = true
}
