plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}
android { namespace = "app.civilight.pro.feature.wiki.impl" }
dependencies {
    implementation(platform(libs.compose.bom))
    api(project(":feature:wiki:api"))
    implementation(project(":feature:home:api"))
    implementation(project(":feature:scenario:api"))
    implementation(project(":feature:mindmap:api"))
    implementation(project(":feature:settings:api"))
    implementation(project(":core:ui"))
    implementation(project(":core:brand"))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.animation)
    implementation(libs.compose.material.icons)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
}
