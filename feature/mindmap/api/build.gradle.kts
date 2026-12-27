plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
}
kotlin {
    sourceSets.wasmJsMain.dependencies {
        api(project(":core:navigation"))
        api(project(":core:model"))
        implementation(libs.kotlinx.serialization.json)
    }
}
