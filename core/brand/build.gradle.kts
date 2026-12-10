plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}
kotlin {
    android {
        namespace = "app.civilight.pro.core.brand"
        compileSdk { version = release(37) { minorApiLevel = 2 } }
        minSdk = 29
        compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
        androidResources { enable = true }
    }
    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
    wasmJs { browser() }
    sourceSets {
        commonMain.dependencies {
            implementation(project(":core:designsystem"))
            implementation(libs.cmp.runtime)
            implementation(libs.cmp.ui)
            implementation(libs.cmp.foundation)
            implementation(libs.cmp.material3)
            implementation(libs.cmp.animation)
            implementation(libs.cmp.material.icons)
            implementation(libs.cmp.components.resources)
        }
    }
}
// 앱 아이콘 고르기에 보이는 그림(안드로이드 런처 아이콘과 같은 벡터를 composeResources에도 둔다 — 웹에서 쓰려고).
compose.resources {
    packageOfResClass = "app.civilight.pro.core.brand.res"
    publicResClass = false
}
