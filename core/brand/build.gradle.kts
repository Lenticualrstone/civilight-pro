plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}
kotlin {
    sourceSets.wasmJsMain.dependencies {
        implementation(project(":core:designsystem"))
        implementation(libs.cmp.runtime)
        implementation(libs.cmp.ui)
        implementation(libs.cmp.foundation)
        implementation(libs.cmp.material3)
        implementation(libs.cmp.animation)
        implementation(libs.cmp.material.icons)
        implementation(libs.cmp.components.resources)
    }
}
// 앱 아이콘 고르기에 보이는 그림. 안드로이드 런처 아이콘과 같은 벡터를 동기화 스크립트가 옮겨 온다.
compose.resources {
    packageOfResClass = "app.civilight.pro.core.brand.res"
    generateResClass = always
    customDirectory("wasmJsMain", provider { layout.projectDirectory.dir("src/app/composeResources") })
}
