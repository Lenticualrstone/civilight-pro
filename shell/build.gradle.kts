plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}
// 앱 껍데기(뿌리 · 화면 쌓기 · 사이드 패널). 안드로이드 앱의 :app 여섯 파일이 여기로 온다.
kotlin {
    sourceSets.wasmJsMain.dependencies {
        api(project(":core:ui"))
        implementation(project(":core:brand"))
        implementation(project(":feature:home:impl"))
        implementation(project(":feature:scenario:impl"))
        implementation(project(":feature:mindmap:impl"))
        implementation(project(":feature:wiki:impl"))
        implementation(project(":feature:settings:impl"))
        implementation(libs.cmp.runtime)
        implementation(libs.cmp.ui)
        implementation(libs.cmp.foundation)
        implementation(libs.cmp.material3)
        implementation(libs.cmp.animation)
        implementation(libs.cmp.material.icons)
        implementation(libs.cmp.adaptive)
        implementation(libs.cmp.navigation3.ui)
        implementation(libs.cmp.lifecycle.runtime.compose)
        implementation(libs.kotlinx.serialization.json)
    }
}
