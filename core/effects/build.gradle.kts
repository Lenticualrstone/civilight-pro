plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}
// 종이 둘레의 빛(light 패키지). 색 · 동작 줄이기는 core:designsystem에서 읽는다.
android { namespace = "app.civilight.pro.core.effects" }
dependencies {
    implementation(platform(libs.compose.bom))
    implementation(project(":core:designsystem"))
    implementation(libs.compose.runtime)
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.animation)
    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
}
