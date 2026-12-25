plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}
android { namespace = "app.civilight.pro.feature.scenario.impl" }
dependencies {
    implementation(platform(libs.compose.bom))
    api(project(":feature:scenario:api"))
    implementation(project(":feature:home:api"))
    implementation(project(":feature:wiki:api"))
    implementation(project(":core:ui"))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.animation)
    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
}
