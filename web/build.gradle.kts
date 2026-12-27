plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
}
// 웹 앱(github.io). 안드로이드 앱과 같은 껍데기(:shell) · 기능 모듈을 브라우저(Compose wasm)에서 그린다.
// 휴대폰과 이어진 동안만 휴대폰 파일을 여는 창 — 브라우저에는 이 창의 설정만 남고, 서버로 보내지 않는다.
kotlin {
    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
    wasmJs {
        outputModuleName = "civilight"
        browser {
            commonWebpackConfig { outputFileName = "civilight.js" }
        }
        binaries.executable()
    }
    // 휴대폰에 닿지 않은 글의 셈. 화면 · 전송을 몰라 :core:check가 함께 짓고 시험한다.
    sourceSets.wasmJsMain { kotlin.srcDir("src/unsent/kotlin") }
    sourceSets.wasmJsMain.dependencies {
        implementation(project(":shell"))
        implementation(project(":core:ui"))
        implementation(project(":core:designsystem"))
        implementation(project(":core:effects"))
        implementation(project(":core:brand"))
        implementation(project(":core:data"))
        implementation(project(":core:format"))
        implementation(project(":core:model"))
        implementation(libs.cmp.runtime)
        implementation(libs.cmp.ui)
        implementation(libs.cmp.foundation)
        implementation(libs.cmp.material3)
        implementation(libs.kotlinx.coroutines.core)
        implementation(libs.kotlinx.serialization.json)
    }
}
