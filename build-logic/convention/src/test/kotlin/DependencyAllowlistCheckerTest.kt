import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * 依赖准入白名单校验器 ([DependencyAllowlistChecker]) 单元测试。
 */
class DependencyAllowlistCheckerTest {
    private lateinit var tempRoot: File

    @BeforeTest
    fun setUp() {
        tempRoot = Files.createTempDirectory("allowlist-checker-test").toFile()
    }

    @AfterTest
    fun tearDown() {
        tempRoot.deleteRecursively()
    }

    @Test
    fun `valid fixture passes with zero violations`() {
        createValidFixture()

        val violations = runCheck()
        assertTrue(violations.isEmpty(), "Expected no violations, got: $violations")
    }

    @Test
    fun `version upgrades pass without allowlist edits`() {
        createValidFixture(
            ktorVersion = "3.9.9",
            iosFromVersion = "9.9.9",
        )
        writeFile(
            "shared/build.gradle.kts",
            """
            plugins {
                id("acme.kmp.library")
                alias(libs.plugins.kotlin.serialization)
            }
            dependencies {
                implementation(project(":core:model"))
                implementation(libs.ktor.client.core)
            }
            """.trimIndent(),
        )

        val violations = runCheck()
        assertTrue(violations.isEmpty(), "Version upgrades should pass, got: $violations")
    }

    @Test
    fun `unapproved library in version catalog is rejected`() {
        createValidFixture(
            extraLibraryLine =
                """
                okhttp = { group = "com.squareup.okhttp3", name = "okhttp", version = "4.12.0" }
                gson = { module = "com.google.code.gson:gson", version = "2.11.0" }
                """.trimIndent(),
        )

        val violations = runCheck()
        assertTrue(violations.any { it.contains("com.squareup.okhttp3:okhttp") })
        assertTrue(violations.any { it.contains("com.google.code.gson:gson") })
    }

    @Test
    fun `unapproved plugin in version catalog is rejected while renamed convention plugin passes`() {
        createValidFixture(
            extraPluginLine = """kover = { id = "org.jetbrains.kotlinx.kover", version = "0.8.0" }""",
        )

        val violations = runCheck()
        assertTrue(violations.size == 1, "Expected 1 violation, got: $violations")
        assertTrue(violations.first().contains("org.jetbrains.kotlinx.kover"))
    }

    @Test
    fun `hardcoded dependency coordinate and unapproved plugin id in gradle script are rejected`() {
        createValidFixture()
        writeFile(
            "features/sample/build.gradle.kts",
            """
            plugins {
                id("com.example.unauthorized")
                id("acme.kmp.library")
            }
            dependencies {
                implementation(project(":core:model"))
                implementation("com.squareup.okhttp3:okhttp:4.12.0")
            }
            """.trimIndent(),
        )

        val violations = runCheck()
        assertTrue(violations.any { it.contains("com.squareup.okhttp3:okhttp:4.12.0") })
        assertTrue(violations.any { it.contains("com.example.unauthorized") })
    }

    @Test
    fun `unapproved ios spm package and tampered url are rejected while removed kit passes`() {
        createValidFixture()
        writeFile(
            "iosApp/project.yml",
            """
            name: iosApp
            packages:
              LogKit:
                url: https://github.com/evil/LogKit-iOS.git
                from: 1.0.0
              Alamofire:
                url: https://github.com/Alamofire/Alamofire.git
                from: 5.9.0
            targets:
              iosApp:
                type: application
            """.trimIndent(),
        )

        val violations = runCheck()
        assertTrue(violations.any { it.contains("LogKit") && it.contains("不一致") })
        assertTrue(violations.any { it.contains("Alamofire") })
    }

    @Test
    fun `missing allowlist file fails immediately`() {
        createValidFixture()
        File(tempRoot, "gradle/dependency-allowlist.txt").delete()

        val violations = runCheck()
        assertTrue(violations.size == 1)
        assertTrue(violations.first().contains("缺少依赖准入白名单文件"))
    }

    private fun runCheck(): List<String> {
        val violations = mutableListOf<String>()
        DependencyAllowlistChecker.check(tempRoot, violations)
        return violations
    }

    private fun createValidFixture(
        ktorVersion: String = "3.1.1",
        iosFromVersion: String = "1.0.0",
        extraLibraryLine: String = "",
        extraPluginLine: String = "",
    ) {
        writeFile(
            "build-logic/convention/build.gradle.kts",
            """
            plugins {
                `kotlin-dsl`
            }
            gradlePlugin {
                plugins {
                    register("kmpLibrary") {
                        id = "acme.kmp.library"
                        implementationClass = "KmpLibraryConventionPlugin"
                    }
                }
            }
            """.trimIndent(),
        )
        writeFile(
            "gradle/dependency-allowlist.txt",
            """
            [gradle-libraries]
            io.ktor:ktor-client-core
            org.jetbrains.kotlin:kotlin-test

            [gradle-plugins]
            org.jetbrains.kotlin.plugin.serialization

            [ios-spm-packages]
            LogKit = https://github.com/e-hai/LogKit-iOS.git
            LibPag = Vendor/LibPag
            """.trimIndent(),
        )
        writeFile(
            "gradle/libs.versions.toml",
            """
            [versions]
            ktor = "$ktorVersion"

            [libraries]
            ktor-client-core = { group = "io.ktor", name = "ktor-client-core", version.ref = "ktor" }
            kotlin-test = { group = "org.jetbrains.kotlin", name = "kotlin-test", version = "2.4.21" }
            $extraLibraryLine

            [plugins]
            kotlin-serialization = { id = "org.jetbrains.kotlin.plugin.serialization", version = "2.4.21" }
            $extraPluginLine
            """.trimIndent(),
        )
        writeFile(
            "iosApp/project.yml",
            """
            name: iosApp
            packages:
              LogKit:
                url: https://github.com/e-hai/LogKit-iOS.git
                from: $iosFromVersion
              LibPag:
                path: Vendor/LibPag
            targets:
              iosApp:
                type: application
            """.trimIndent(),
        )
    }

    private fun writeFile(
        relPath: String,
        content: String,
    ) {
        val target = File(tempRoot, relPath)
        target.parentFile.mkdirs()
        target.writeText(content + "\n")
    }
}
