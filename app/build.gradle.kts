import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// 버전 = a.b.c.d-에이전트 (gradle.properties). versionCode = a·10⁹ + b·10⁶ + c·10³ + d (늘 커진다)
val civVersion = providers.gradleProperty("civilight.version").get()
val civAgent = providers.gradleProperty("civilight.agent").get()
val civCode = civVersion.split(".").map { it.toInt() }.let { (a, b, c, d) ->
    require(a in 0..1 && b in 0..999 && c in 0..999 && d in 0..999) { "버전 범위: $civVersion" }
    a * 1_000_000_000 + b * 1_000_000 + c * 1_000 + d
}

// 릴리스 서명: 저장소 밖 파일. CIVILIGHT_SIGNING 환경 변수 또는 ~/.civilight-keys/signing.properties
val signingFile = (System.getenv("CIVILIGHT_SIGNING")?.let(::File)
    ?: File(System.getProperty("user.home"), ".civilight-keys/signing.properties"))
val signingProps = Properties().apply { if (signingFile.exists()) signingFile.inputStream().use(::load) }

android {
    namespace = "app.civilight.pro"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }
    defaultConfig {
        applicationId = "app.civilight.pro"
        minSdk = 29
        targetSdk = 37
        versionCode = civCode
        versionName = "$civVersion-$civAgent"
    }
    signingConfigs {
        if (signingProps.isNotEmpty()) create("release") {
            storeFile = File(signingFile.parentFile, signingProps.getProperty("storeFile"))
            storePassword = signingProps.getProperty("storePassword")
            keyAlias = signingProps.getProperty("keyAlias")
            keyPassword = signingProps.getProperty("keyPassword")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
        debug {
            applicationIdSuffix = ".debug"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(project(":core:ui"))
    implementation(project(":core:brand"))
    // 화면 전환 · 스플래시 · 뒤 배경(앱 껍데기)과 연출 확인 화면(app/src/debug)이 쓴다.
    implementation(project(":core:effects"))
    // QR 무선 연결 「연결만 해 보기」 화면(app/src/debug)만 쓴다. 정식 화면이 생기기 전까지 릴리스에는 넣지 않는다
    // (그래서 인터넷 권한도 디버그 빌드에만 들어간다 — core:link 매니페스트).
    debugImplementation(project(":core:link"))
    // 설정 › 「웹에 연결」의 QR 찍기(구글 코드 스캐너, 카메라 권한 없음). 디버그 빌드만 —
    // 오픈소스가 아니고(ML Kit 약관) 사용 지표를 구글로 보내므로 정식에 넣을지는 따로 정한다(artifact research/qr-scanner-and-link-service.md).
    debugImplementation(libs.play.services.code.scanner)
    listOf("home", "scenario", "mindmap", "wiki", "settings").forEach {
        implementation(project(":feature:$it:impl"))
    }
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.splashscreen)
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.animation)
    implementation(libs.compose.material.icons)
    implementation(libs.compose.adaptive)
    implementation(libs.navigation3.runtime)
    implementation(libs.navigation3.ui)
}
