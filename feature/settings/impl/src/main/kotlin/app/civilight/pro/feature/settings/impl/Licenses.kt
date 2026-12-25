package app.civilight.pro.feature.settings.impl

import app.civilight.pro.core.ui.AppCopy

/** 라이선스의 종류와 앱에 든 전문(assets/licenses). */
internal enum class Terms(val label: String, val file: String?) {
    Apache("Apache 2.0", "apache-2.0.txt"), Mit("MIT", "mit.txt"), Bsd("BSD 3-Clause", "bsd-3-clause.txt"), Ofl("OFL 1.1", "ofl-1.1.txt"),
    Google("Google 약관", null),
}

/** 앱에 든 오픈소스 하나. [owner] = 저작권 표시(원문 그대로). */
internal class License(val id: String, val name: String, val terms: Terms, val owner: String, val links: List<Pair<String, String>> = emptyList(), val use: (AppCopy) -> String)

/** 앱에 실제로 들어가는 것만 적는다. 의존성이나 옮겨 온 코드를 더하고 빼면 여기도 고친다(전이 의존은 releaseRuntimeClasspath로 확인). */
internal val Licenses = listOf(
    License("androidx", "AndroidX · Compose · Material 3", Terms.Apache, "Copyright The Android Open Source Project") { "화면과 기본 부품" },
    License("kotlin", "Kotlin · serialization · coroutines", Terms.Apache, "Copyright 2010–2026 JetBrains s.r.o. and contributors") { "언어 · 파일 저장" },
    License("icons", "Material Icons", Terms.Apache, "Copyright Google LLC") { "아이콘" },
    License("pretendard", "프리텐다드", Terms.Ofl, PRETENDARD) { "글꼴" },
    License("webrtc", "WebRTC", Terms.Bsd, "Copyright (c) 2011, The WebRTC project authors. All rights reserved.") { "웹 연결" },
    License("okhttp", "OkHttp · Okio", Terms.Apache, "Copyright Square, Inc.") { "웹 연결" },
    License(
        "scanner", "Google 코드 스캐너", Terms.Google, "Google Play 서비스와 ML Kit의 부품 · Google 약관에 따라 사용",
        listOf("ML Kit 약관" to "https://developers.google.com/ml-kit/terms", "Android SDK 약관" to "https://developer.android.com/studio/terms"),
    ) { "QR 스캔" },
    License("firebase", "Firebase 부품 · Dagger", Terms.Apache, "Copyright Google LLC\nCopyright The Dagger Authors") { "QR 스캔에 딸린 부품" },
    License("small", "Guava · JSpecify · javax.inject", Terms.Apache, "Copyright The Guava Authors\nCopyright The JSpecify Authors\nCopyright The JSR-330 Expert Group") { "기본 부품에 딸린 부품" },
    License("voice-glow", "voice-glow", Terms.Mit, "Copyright (c) 2026 Jakub Antalik") { "배경 빛의 짜임" },
    License("iq", "Inigo Quilez 셰이더 조각", Terms.Mit, "Copyright (c) Inigo Quilez") { "화면 연출" },
    License("radix", "Radix Colors", Terms.Mit, "Copyright (c) 2021-2022 Modulz\nCopyright (c) 2022-Present WorkOS") { "테마의 회색" },
    License("jsoncanvas", "JSON Canvas", Terms.Mit, "Copyright (c) 2024 Obsidian.md") { "${it.nodes} 파일 형식" },
)

private const val PRETENDARD = "Copyright (c) 2021, Kil Hyung-jin (https://github.com/orioncactus/pretendard), with Reserved Font Name 'Pretendard'.\n" +
    "Copyright 2014-2021 Adobe (http://www.adobe.com/), with Reserved Font Name 'Source'.\n" +
    "Copyright (c) 2016 The Inter Project Authors (https://github.com/rsms/inter), with Reserved Font Name 'Inter'.\n" +
    "Copyright 2021 The M+ FONTS Project Authors (https://github.com/coz-m/MPLUS_FONTS), with Reserved Font Name 'M PLUS 1'."

/** 75칸에 맞춰 끊어 둔 전문을 좁은 화면에서도 읽게 문단으로 잇는다. 글은 한 자도 바꾸지 않고 줄바꿈과 들여쓰기만 고친다. */
internal fun unwrap(text: String): String = buildString {
    var last = ""
    for (raw in text.lines()) {
        val line = raw.trim()
        if (line.isNotEmpty() && line.all { it == '-' }) continue
        when {
            line.isEmpty() -> if (isNotEmpty() && !endsWith("\n\n")) append("\n\n")
            last.isEmpty() -> append(line)
            // 짧게 끝난 줄은 제목이나 문단의 끝이다. 글머리표는 새 줄에서.
            last.length < 45 || line.startsWith("* ") -> append('\n').append(line)
            else -> append(' ').append(line)
        }
        last = line
    }
}.trim()
