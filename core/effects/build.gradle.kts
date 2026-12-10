plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}
// 탐정 시안 실시간 연출(AGSL RuntimeShader, API 33+) · API 29–32 대체 그림. 다른 core 모듈에 기대지 않는다.
android { namespace = "app.civilight.pro.core.effects" }
dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.compose.runtime)
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.animation)
    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
}
