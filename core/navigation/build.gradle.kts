plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}
android { namespace = "app.civilight.pro.core.navigation" }
dependencies {
    implementation(platform(libs.compose.bom))
    api(libs.navigation3.runtime)
    implementation(libs.compose.runtime)
}
