plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
}
// 웹 앱(github.io). 안드로이드 앱과 같은 껍데기(:shell) · 기능 모듈을 브라우저(Compose wasm)에서 그린다.
// 저장은 브라우저 안(IndexedDB) — 서버로 보내지 않는다.

// 앱에 넣은 테마 · 템플릿(core:data 안드로이드 assets)을 웹 코드로 싣는다(같은 파일 하나를 두 곳이 쓰게).
val bundledSrc = rootProject.layout.projectDirectory.dir("core/data/src/androidMain/assets")
val bundledOut = layout.buildDirectory.dir("generated/bundled/kotlin")
val generateBundled = tasks.register("generateBundled") {
    val src = bundledSrc.asFile
    val outDir = bundledOut
    inputs.dir(src)
    outputs.dir(outDir)
    doLast {
        fun lit(t: String) = buildString {
            append('"')
            for (c in t) when (c) {
                '\\' -> append("\\\\"); '"' -> append("\\\""); '$' -> append("\\$")
                '\n' -> append("\\n"); '\r' -> append("\\r"); '\t' -> append("\\t")
                else -> append(c)
            }
            append('"')
        }
        val sb = StringBuilder()
        sb.append("package app.civilight.pro.web\n\n")
        sb.append("// 생성됨(web/build.gradle.kts generateBundled): core/data 안드로이드 assets. 고치지 말 것.\n")
        sb.append("internal object Bundled {\n    val files: Map<String, String> = mapOf(\n")
        src.walkTopDown().filter { it.isFile }.sortedBy { it.invariantSeparatorsPath }.forEach { f ->
            sb.append("        ").append(lit(f.relativeTo(src).invariantSeparatorsPath)).append(" to ").append(lit(f.readText())).append(",\n")
        }
        sb.append("    )\n}\n")
        val dir = outDir.get().asFile.resolve("app/civilight/pro/web")
        dir.mkdirs()
        dir.resolve("Bundled.kt").writeText(sb.toString())
    }
}

kotlin {
    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
    wasmJs {
        outputModuleName = "civilight"
        browser {
            commonWebpackConfig { outputFileName = "civilight.js" }
        }
        binaries.executable()
    }
    sourceSets {
        wasmJsMain {
            kotlin.srcDir(generateBundled.map { bundledOut.get() })
            dependencies {
                implementation(project(":shell"))
            implementation(project(":core:designsystem"))
                implementation(project(":core:ui"))
                implementation(libs.cmp.runtime)
                implementation(libs.cmp.ui)
                implementation(libs.cmp.foundation)
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.cmp.material3)
                implementation(project(":core:data"))
                implementation(project(":core:format"))
                implementation(project(":core:model"))
            }
        }
    }
}
