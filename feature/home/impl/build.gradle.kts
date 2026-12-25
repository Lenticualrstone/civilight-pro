plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}
android { namespace = "app.civilight.pro.feature.home.impl" }
dependencies {
    implementation(platform(libs.compose.bom))
    api(project(":feature:home:api"))
    implementation(project(":feature:scenario:api"))
    implementation(project(":feature:mindmap:api"))
    implementation(project(":feature:wiki:api"))
    implementation(project(":feature:settings:api"))
    implementation(project(":core:ui"))
    implementation(project(":core:brand"))
    // 홈 무대(모래시계 · 현상 액자 · 기울기 · 뒤 배경 처리). 홈 · 모래시계 색 화면만 쓴다.
    implementation(project(":core:effects"))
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
