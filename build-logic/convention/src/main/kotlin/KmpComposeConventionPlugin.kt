import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.ExtensionAware
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.getByType
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import project.libsCatalog

/**
 * 跨平台 Compose Multiplatform 约定插件。
 * 为 KMP 模块注入 CMP 基础依赖（Material3, Runtime, Foundation, UI, Lifecycle, Koin Compose）与双端 UI 测试能力。
 */
class KmpComposeConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            with(pluginManager) {
                apply("org.jetbrains.compose")
                apply("org.jetbrains.kotlin.plugin.compose")
            }

            // AGP 9 KMP 库默认关闭 Android 资源处理，启用 Compose Resources 模块需显式开启
            pluginManager.withPlugin("com.android.kotlin.multiplatform.library") {
                extensions.configure<KotlinMultiplatformExtension> {
                    (this as ExtensionAware).extensions.configure<KotlinMultiplatformAndroidLibraryTarget>("android") {
                        androidResources.enable = true
                    }
                }
            }

            extensions.getByType<KotlinMultiplatformExtension>().apply {
                sourceSets.getByName("commonMain").dependencies {
                    implementation(libsCatalog.findLibrary("compose-runtime").get())
                    implementation(libsCatalog.findLibrary("compose-foundation").get())
                    implementation(libsCatalog.findLibrary("compose-material3").get())
                    implementation(libsCatalog.findLibrary("compose-ui").get())
                    implementation(libsCatalog.findLibrary("compose-components-resources").get())
                    implementation(libsCatalog.findLibrary("androidx-lifecycle-viewmodel").get())
                    implementation(libsCatalog.findLibrary("androidx-lifecycle-runtime-compose").get())
                    implementation(libsCatalog.findLibrary("koin-compose").get())
                    implementation(libsCatalog.findLibrary("koin-compose-viewmodel").get())
                }

                sourceSets.getByName("commonTest").dependencies {
                    implementation(libsCatalog.findLibrary("jetbrains-compose-ui-test").get())
                }

                sourceSets.findByName("androidHostTest")?.dependencies {
                    implementation(libsCatalog.findLibrary("robolectric").get())
                    implementation(libsCatalog.findLibrary("androidx-compose-ui-test-manifest").get())
                }
            }
        }
    }
}
