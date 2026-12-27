plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}
kotlin {
    sourceSets.wasmJsMain.dependencies {
        api(project(":core:data"))
        api(project(":core:designsystem"))
        api(project(":core:navigation"))
        api(project(":core:effects"))
        implementation(libs.cmp.runtime)
        implementation(libs.cmp.ui)
        implementation(libs.cmp.foundation)
        implementation(libs.cmp.material3)
        implementation(libs.cmp.animation)
        implementation(libs.cmp.material.icons)
        implementation(libs.cmp.adaptive)
        implementation(libs.cmp.navigation3.ui)
    }
}
