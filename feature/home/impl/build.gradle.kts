plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}
kotlin {
    android {
        namespace = "app.civilight.pro.feature.home.impl"
        compileSdk { version = release(37) { minorApiLevel = 2 } }
        minSdk = 29
        compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
    }
    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
    wasmJs { browser() }
    sourceSets {
        commonMain.dependencies {
            api(project(":feature:home:api"))
            implementation(project(":feature:scenario:api"))
            implementation(project(":feature:mindmap:api"))
            implementation(project(":feature:wiki:api"))
            implementation(project(":feature:settings:api"))
            implementation(project(":core:effects"))
            implementation(libs.cmp.adaptive)
            implementation(libs.cmp.runtime)
            implementation(libs.cmp.ui)
            implementation(libs.cmp.foundation)
            implementation(libs.cmp.material3)
            implementation(libs.cmp.animation)
            implementation(libs.cmp.material.icons)
            implementation(libs.kotlinx.serialization.json)
            implementation(project(":core:ui"))
            implementation(project(":core:brand"))
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.core.ktx)
        }
    }
}
