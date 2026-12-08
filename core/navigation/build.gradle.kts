plugins {
    alias(libs.plugins.myproject.kmp.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    android {
        namespace = "xxx.yyy.zzz.core.navigation"
    }

    sourceSets {
        commonMain.dependencies {
            api(libs.androidx.navigation3.runtime)
            api(libs.jetbrains.navigation3.ui)
            api(libs.androidx.savedstate)
            api(libs.kotlinx.collections.immutable)
            api(libs.kotlinx.serialization.json)
            implementation(libs.compose.runtime)
            implementation(libs.compose.ui)
            implementation(libs.androidx.lifecycle.viewmodel.navigation3)
        }

        getByName("androidHostTest").dependencies {
            implementation(libs.robolectric)
        }
    }
}
