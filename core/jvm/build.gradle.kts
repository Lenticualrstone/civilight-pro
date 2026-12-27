plugins {
    alias(libs.plugins.kotlin.multiplatform)
}
// JVM에만 있는 이름(java.io.File · java.util.zip · MessageDigest …)을 웹에서 같은 이름으로 흉내 낸다. core/jvm/MODULE.md
kotlin {
    sourceSets.wasmJsMain.dependencies {
        implementation(libs.kotlinx.coroutines.core)
    }
}
