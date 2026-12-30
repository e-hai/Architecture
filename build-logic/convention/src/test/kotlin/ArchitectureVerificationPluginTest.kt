import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * 工程架构红线自动化校验插件 ([ArchitectureVerificationPlugin]) 单元测试。
 * 重点覆盖跨操作系统路径分隔符（Windows 反斜杠与 Unix 正斜杠）下的规则判定一致性。
 */
class ArchitectureVerificationPluginTest {
    private lateinit var tempRoot: File
    private val plugin = ArchitectureVerificationPlugin()

    @BeforeTest
    fun setUp() {
        tempRoot = Files.createTempDirectory("arch-verification-test").toFile()
    }

    @AfterTest
    fun tearDown() {
        tempRoot.deleteRecursively()
    }

    @Test
    fun `ios bridge delegates may import native sdk while non bridge swift files are rejected`() {
        createMinimalAllowlist()
        writeFile(
            "iosApp/Sources/Bridge/Delegates/IosLogDelegate.swift",
            """
            import Foundation
            import LogKit
            """.trimIndent(),
        )
        writeFile(
            "iosApp/Sources/iOSApp.swift",
            """
            import SwiftUI
            import LogKit
            """.trimIndent(),
        )

        val violations = plugin.verify(tempRoot)
        assertTrue(
            violations.none { it.contains("IosLogDelegate.swift") },
            "Bridge delegates should be allowed to import native SDKs, got: $violations",
        )
        assertTrue(
            violations.any {
                it.contains("[iOS 原生 SDK 泄露]") && it.contains("iosApp/Sources/iOSApp.swift:2")
            },
            "Expected non-bridge iOS SDK import violation with Unix relative path, got: $violations",
        )
    }

    @Test
    fun `non test suffix helpers in test source sets are exempted while main sources are checked`() {
        createMinimalAllowlist()
        writeFile(
            "shared/src/commonTest/kotlin/xxx/yyy/zzz/shared/TestSupportFixture.kt",
            """
            package xxx.yyy.zzz.shared

            suspend fun runHelper() {
                println("debug fixture")
            }
            """.trimIndent(),
        )
        writeFile(
            "shared/src/commonMain/kotlin/xxx/yyy/zzz/shared/LeakyEntry.kt",
            """
            package xxx.yyy.zzz.shared

            suspend fun leakyCall() {
                println("forbidden raw log")
            }
            """.trimIndent(),
        )

        val violations = plugin.verify(tempRoot)
        assertTrue(
            violations.none { it.contains("TestSupportFixture.kt") },
            "Test helper files under commonTest should be exempted, got: $violations",
        )
        assertTrue(
            violations.any {
                it.contains("[裸日志违规]") &&
                    it.contains("shared/src/commonMain/kotlin/xxx/yyy/zzz/shared/LeakyEntry.kt")
            },
            "Expected raw logging violation in commonMain, got: $violations",
        )
        assertTrue(
            violations.any {
                it.contains("[Swift @Throws 违规]") &&
                    it.contains("shared/src/commonMain/kotlin/xxx/yyy/zzz/shared/LeakyEntry.kt")
            },
            "Expected Swift @Throws violation in commonMain, got: $violations",
        )
    }

    @Test
    fun `isTestSourcePath normalizes both unix and windows separators`() {
        assertTrue(plugin.isTestSourcePath("shared/src/commonTest/kotlin/Fixture.kt"))
        assertTrue(plugin.isTestSourcePath("""shared\src\commonTest\kotlin\Fixture.kt"""))
        assertTrue(plugin.isTestSourcePath("""features\home\impl\src\androidHostTest\kotlin\Helper.kt"""))
        assertTrue(plugin.isTestSourcePath("""core\pag\src\iosTest\kotlin\Support.kt"""))
        assertFalse(plugin.isTestSourcePath("""shared\src\commonMain\kotlin\App.kt"""))
    }

    private fun createMinimalAllowlist() {
        writeFile(
            "gradle/dependency-allowlist.txt",
            """
            [gradle-libraries]
            org.jetbrains.kotlin:kotlin-test

            [gradle-plugins]
            org.jetbrains.kotlin.multiplatform

            [ios-spm-packages]
            LogKit = https://github.com/e-hai/LogKit-iOS.git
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
