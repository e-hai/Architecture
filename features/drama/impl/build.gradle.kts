plugins {
    alias(libs.plugins.myproject.kmp.feature.impl)
}

kotlin {
    android {
        namespace = "xxx.yyy.zzz.feature.drama.impl"
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":features:drama:api"))
            implementation(project(":core:datastore"))
            implementation(project(":core:video"))
            implementation(project(":core:log"))
            implementation(libs.kotlinx.collections.immutable)
        }
    }
}
