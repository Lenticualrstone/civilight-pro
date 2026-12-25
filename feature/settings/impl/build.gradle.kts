plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}
android { namespace = "app.civilight.pro.feature.settings.impl" }
dependencies {
    implementation(platform(libs.compose.bom))
    api(project(":feature:settings:api"))
    implementation(project(":feature:home:api"))
    implementation(project(":core:ui"))
    implementation(project(":core:brand"))
    implementation(project(":core:plugin"))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.animation)
    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
}
