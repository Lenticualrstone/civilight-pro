plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
}
kotlin {
    sourceSets.wasmJsMain.dependencies {
        implementation(project(":core:designsystem"))
        implementation(libs.cmp.runtime)
        implementation(libs.cmp.ui)
        implementation(libs.cmp.foundation)
        implementation(libs.cmp.animation)
        implementation(libs.cmp.lifecycle.runtime.compose)
        implementation(libs.kotlinx.coroutines.core)
    }
}
