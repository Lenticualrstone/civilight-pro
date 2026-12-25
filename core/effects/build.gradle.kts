plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}
// 새 디자인의 빛(light 패키지)과 옛 탐정 시안 연출. 색 · 동작 줄이기는 core:designsystem에서 읽는다.
android { namespace = "app.civilight.pro.core.effects" }
dependencies {
    implementation(platform(libs.compose.bom))
    implementation(project(":core:designsystem"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.compose.runtime)
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.animation)
    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
}
