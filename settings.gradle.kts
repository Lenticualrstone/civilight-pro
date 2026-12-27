pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // 웹 빌드(:web, Kotlin/Wasm)가 받는 도구 — Node.js · Yarn · Binaryen(배포 파일 줄이기). 이 그룹만 이 주소에서.
        exclusiveContent {
            forRepository {
                ivy("https://nodejs.org/dist") {
                    name = "Node.js"
                    patternLayout { artifact("v[revision]/[artifact](-v[revision]-[classifier]).[ext]") }
                    metadataSources { artifact() }
                }
            }
            filter { includeGroup("org.nodejs") }
        }
        exclusiveContent {
            forRepository {
                ivy("https://github.com/yarnpkg/yarn/releases/download") {
                    name = "Yarn"
                    patternLayout { artifact("v[revision]/[artifact](-v[revision]).[ext]") }
                    metadataSources { artifact() }
                }
            }
            filter { includeGroup("com.yarnpkg") }
        }
        exclusiveContent {
            forRepository {
                ivy("https://github.com/WebAssembly/binaryen/releases/download") {
                    name = "Binaryen"
                    patternLayout { artifact("version_[revision]/binaryen-version_[revision]-[classifier].[ext]") }
                    metadataSources { artifact() }
                }
            }
            filter { includeGroup("com.github.webassembly") }
        }
    }
}
rootProject.name = "civilight-pro"

// 이 갈래는 웹(Kotlin/Wasm)만 짓는다. 안드로이드 앱은 main 브랜치에 있고, 화면 · 셈 파일은 tools/sync-app.py가 글자 그대로 옮겨 온다.
include(":core:jvm")
include(":core:model", ":core:format", ":core:plugin")
include(":core:data", ":core:designsystem", ":core:brand", ":core:ui", ":core:navigation")
include(":core:effects")
include(":core:check")
listOf("home", "scenario", "mindmap", "wiki", "settings").forEach {
    include(":feature:$it:api", ":feature:$it:impl")
}
include(":shell")
include(":web")
