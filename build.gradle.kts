plugins {
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.compose.multiplatform) apply false
}

// 모든 모듈의 공통 설정(모듈 build 파일에는 이름과 의존성만).
// - 대상은 웹(wasmJs) 하나.
// - 소스 자리는 둘: src/app(tools/sync-app.py가 안드로이드 앱에서 옮겨 옴, 손으로 고치지 않음) · src/web(웹에만 있는 것).
// - :core:jvm(java.io.File 등 JVM 흉내)은 어디서나 보인다. 옮겨 온 파일의 java.* 이름이 그것으로 이어진다.
subprojects {
    pluginManager.withPlugin("org.jetbrains.kotlin.multiplatform") {
        extensions.configure<org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension> {
            @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
            wasmJs { if (path == ":core:check") nodejs() else browser() }
            sourceSets.wasmJsMain {
                kotlin.srcDirs("src/app/kotlin", "src/web/kotlin")
                resources.srcDirs("src/app/resources", "src/web/resources")
                if (path != ":core:jvm") dependencies { implementation(project(":core:jvm")) }
                // 안드로이드에서는 이미 굳은 것이 Compose Multiplatform에서는 아직 「실험」으로 남아 있을 때가 있다. 앱의 파일에는 그 표시가 없다.
                pluginManager.withPlugin("org.jetbrains.compose") {
                    if (path != ":core:check") languageSettings.optIn("androidx.compose.foundation.ExperimentalFoundationApi")
                }
            }
        }
    }
}

// 웹 빌드 도구는 settings의 저장소에서 받는다(플러그인이 프로젝트 저장소를 더하지 않게 — FAIL_ON_PROJECT_REPOS 유지).
allprojects {
    plugins.withType<org.jetbrains.kotlin.gradle.targets.js.nodejs.NodeJsPlugin> {
        extensions.findByType<org.jetbrains.kotlin.gradle.targets.js.nodejs.NodeJsEnvSpec>()?.downloadBaseUrl?.set(null as String?)
    }
    plugins.withType<org.jetbrains.kotlin.gradle.targets.js.nodejs.NodeJsRootPlugin> {
        extensions.findByType<org.jetbrains.kotlin.gradle.targets.js.nodejs.NodeJsEnvSpec>()?.downloadBaseUrl?.set(null as String?)
    }
    plugins.withType<org.jetbrains.kotlin.gradle.targets.js.yarn.YarnPlugin> {
        extensions.findByType<org.jetbrains.kotlin.gradle.targets.js.yarn.YarnRootEnvSpec>()?.downloadBaseUrl?.set(null as String?)
    }
    plugins.withType<org.jetbrains.kotlin.gradle.targets.wasm.nodejs.WasmNodeJsPlugin> {
        extensions.findByType<org.jetbrains.kotlin.gradle.targets.wasm.nodejs.WasmNodeJsEnvSpec>()?.downloadBaseUrl?.set(null as String?)
    }
    plugins.withType<org.jetbrains.kotlin.gradle.targets.wasm.nodejs.WasmNodeJsRootPlugin> {
        extensions.findByType<org.jetbrains.kotlin.gradle.targets.wasm.nodejs.WasmNodeJsEnvSpec>()?.downloadBaseUrl?.set(null as String?)
    }
    plugins.withType<org.jetbrains.kotlin.gradle.targets.wasm.yarn.WasmYarnPlugin> {
        extensions.findByType<org.jetbrains.kotlin.gradle.targets.wasm.yarn.WasmYarnRootEnvSpec>()?.downloadBaseUrl?.set(null as String?)
    }
    plugins.withType<org.jetbrains.kotlin.gradle.targets.wasm.binaryen.BinaryenPlugin> {
        extensions.findByType<org.jetbrains.kotlin.gradle.targets.wasm.binaryen.BinaryenEnvSpec>()?.downloadBaseUrl?.set(null as String?)
    }
}
