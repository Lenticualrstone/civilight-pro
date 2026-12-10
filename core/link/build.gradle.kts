plugins {
    alias(libs.plugins.android.library)
}
// QR 무선 연결(웹 ↔ 휴대폰) 연결 층. 앱 자료형을 모른다 — 다른 core 모듈에 기대지 않는다.
// 규약: artifact 저장소 research/qr-wireless-edit.md 6절(웹 쪽 기준 구현 link.js와 같은 규약).
android { namespace = "app.civilight.pro.core.link" }
dependencies {
    api(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.webrtc.android)
    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
}
