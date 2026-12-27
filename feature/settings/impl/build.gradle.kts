plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}
kotlin {
    sourceSets.wasmJsMain.dependencies {
        api(project(":feature:settings:api"))
        implementation(project(":feature:home:api"))
        implementation(project(":feature:scenario:api"))
        implementation(project(":feature:mindmap:api"))
        implementation(project(":feature:wiki:api"))
        implementation(project(":core:ui"))
        implementation(project(":core:brand"))
        implementation(project(":core:plugin"))
        implementation(libs.cmp.runtime)
        implementation(libs.cmp.ui)
        implementation(libs.cmp.foundation)
        implementation(libs.cmp.material3)
        implementation(libs.cmp.animation)
        implementation(libs.cmp.material.icons)
        implementation(libs.kotlinx.serialization.json)
    }
}
