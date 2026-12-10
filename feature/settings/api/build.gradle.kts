plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.serialization)
}
android { namespace = "app.civilight.pro.feature.settings.api" }
dependencies {
    api(project(":core:navigation"))
    api(project(":core:model"))
    implementation(libs.kotlinx.serialization.json)
}
