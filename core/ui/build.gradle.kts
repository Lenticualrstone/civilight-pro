plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}
android { namespace = "app.civilight.pro.core.ui" }
dependencies {
    implementation(platform(libs.compose.bom))
    api(project(":core:data"))
    api(project(":core:designsystem"))
    api(project(":core:navigation"))
    // 실시간 연출(전환 · 순간 · 봉인 · 뒤 배경). 기능 모듈은 core:ui를 거쳐 쓴다.
    api(project(":core:effects"))
    api(libs.androidx.activity.compose)
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.animation)
    implementation(libs.compose.material.icons)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.adaptive)
    implementation(libs.androidx.window)
    implementation(libs.navigation3.ui)
    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
}
