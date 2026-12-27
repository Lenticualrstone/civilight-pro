plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
}

// 앱의 시험이 있는 모듈. 시험은 tools/sync-app.py가 src/app/<모듈>로 옮긴다(웹에서 못 쓰는 것이 남은 모듈의 시험은 옮기지 않음).
val checked = listOf("model", "format", "plugin", "data").filter { file("src/app/$it").isDirectory }

kotlin {
    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
    wasmJs {
        nodejs()
        binaries.executable()
    }
    sourceSets.wasmJsMain {
        // 시험이 모듈 안쪽(internal)을 보므로 모듈을 물리지 않고 소스를 함께 짓는다.
        checked.forEach { kotlin.srcDirs("src/app/$it", "../$it/src/app/kotlin", "../$it/src/web/kotlin") }
        kotlin.srcDir("src/app/index")
        // 웹 앱의 셈 가운데 화면 · 전송을 모르는 것.
        kotlin.srcDir("../../web/src/unsent/kotlin")
        dependencies {
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
        }
    }
}
