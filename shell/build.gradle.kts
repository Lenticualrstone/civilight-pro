plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
}
// 앱 껍데기(뿌리 · 화면 쌓기 · 사이드 패널 · 액체 전환). 안드로이드 앱(:app)과 웹 앱(:web)이 함께 쓴다.
kotlin {
    android {
        namespace = "app.civilight.pro.shell"
        compileSdk { version = release(37) { minorApiLevel = 2 } }
        minSdk = 29
        compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
    }
    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
    wasmJs { browser() }
    sourceSets {
        commonMain.dependencies {
            api(project(":core:ui"))
            implementation(project(":core:brand"))
            implementation(project(":core:effects"))
            listOf("home", "scenario", "mindmap", "wiki", "settings").forEach {
                implementation(project(":feature:$it:impl"))
            }
            implementation(libs.cmp.runtime)
            implementation(libs.cmp.ui)
            implementation(libs.cmp.foundation)
            implementation(libs.cmp.material3)
            implementation(libs.cmp.animation)
            implementation(libs.cmp.material.icons)
            implementation(libs.cmp.adaptive)
            implementation(libs.cmp.navigation3.ui)
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
        }
    }
}
