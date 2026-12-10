plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}
kotlin {
    android {
        namespace = "app.civilight.pro.core.ui"
        compileSdk { version = release(37) { minorApiLevel = 2 } }
        minSdk = 29
        compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
    }
    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
    wasmJs { browser() }
    sourceSets {
        commonMain.dependencies {
            api(project(":core:data"))
            api(project(":core:designsystem"))
            api(project(":core:navigation"))
            // 실시간 연출(전환 · 순간 · 봉인 · 뒤 배경). 기능 모듈은 core:ui를 거쳐 쓴다.
            api(project(":core:effects"))
            implementation(libs.cmp.runtime)
            implementation(libs.cmp.ui)
            implementation(libs.cmp.foundation)
            implementation(libs.cmp.material3)
            implementation(libs.cmp.animation)
            implementation(libs.cmp.material.icons)
            implementation(libs.cmp.adaptive)
        }
        androidMain.dependencies {
            api(libs.androidx.activity.compose)
            implementation(libs.androidx.window)
        }
    }
}
