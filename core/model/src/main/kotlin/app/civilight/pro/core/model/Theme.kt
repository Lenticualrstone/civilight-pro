package app.civilight.pro.core.model

/**
 * 테마 토큰(병합본 `*.theme.json`에서 읽은 것). 색은 ARGB Long.
 * 의미 이름은 Material 3 색 역할과 같다.
 */
data class ThemeTokens(
    val id: String,
    val nameKo: String,
    val nameEn: String,
    val description: String,
    val isDefault: Boolean,
    val light: ColorRoles,
    val dark: ColorRoles,
    val shape: ShapeTokens,
    /** 부분 → "surface" | "container" | "inverse". 라이트/다크 따로. */
    val surfaceLight: Map<String, String>,
    val surfaceDark: Map<String, String>,
    /** 사용자가 불러온 테마면 false. */
    val builtin: Boolean = true,
)

data class ColorRoles(
    val primary: Long,
    val onPrimary: Long,
    val primaryContainer: Long,
    val onPrimaryContainer: Long,
    val secondary: Long,
    val onSecondary: Long,
    val tertiary: Long,
    val onTertiary: Long,
    val background: Long,
    val onBackground: Long,
    val surface: Long,
    val surfaceContainer: Long,
    val onSurface: Long,
    val onSurfaceVariant: Long,
    val outline: Long,
    val outlineVariant: Long,
    val inverseSurface: Long,
    val inverseOnSurface: Long,
    val inversePrimary: Long,
    /** 보라 = 지금 · 나의 동작(보내기 · 지금 화자 링 · 고른 것 · 켜진 상태). 없으면 [primary]. 넓은 주 버튼은 [primary](먹). */
    val accent: Long = primary,
    val onAccent: Long = onPrimary,
    /** 고른 것의 옅은 면(고른 노드 · 지금 화자). */
    val accentContainer: Long = primaryContainer,
    /** 남보라 = 이어짐 · 참조(링크 · 각주 번호 · 관계 이름). */
    val link: Long = accent,
    /** 링크를 누르는 동안의 옅은 면. */
    val linkContainer: Long = surfaceContainer,
    /** 라일락 = 보조 정보(머리말 · 분류 칩). */
    val subtle: Long = onSurfaceVariant,
    /** 고른 칩 · 고른 목록 행의 옅은 면. */
    val subtleContainer: Long = surfaceContainer,
    /** 은 = 메타(시각 · 분량). */
    val meta: Long = onSurfaceVariant,
    /** 발광 = 순간 · 「쓰는 중」 구슬. */
    val glow: Long = accent,
    /** 금 머리카락 선 · 액자. 금 글자 · 아이콘은 [tertiary]. */
    val markLine: Long = tertiary,
    /** 인포박스 머리 같은 금의 옅은 면. */
    val markContainer: Long = surfaceContainer,
    /** 반대 색 띠(사이드 패널 · 장면 블록) 위의 강조. */
    val accentOnBand: Long = inversePrimary,
    val linkOnBand: Long = inversePrimary,
    val markOnBand: Long = inverseOnSurface,
    val subtleOnBand: Long = inverseOnSurface,
    /** 띠 위 지금 항목의 옅은 면. */
    val bandSelection: Long = inverseSurface,
)

/** 모서리(dp). */
data class ShapeTokens(
    val small: Float = 8f,
    val medium: Float = 16f,
    val large: Float = 24f,
    val blockScene: Float = 0f,
    val blockNote: Float = 14f,
)

enum class DarkMode { System, Light, Dark }

/**
 * 화면에 쓰는 이름 묶음(설정 › 용어 · 말투). 화면 글자만 바꾼다 — 프로젝트 파일 · 분류 이름 · 저장 값은 그대로.
 * Standard = 누구나 아는 앱 말, Detective = 공간 · 기록 이름만 탐정물처럼, DetectiveFull = 프로젝트 · 원고 · 위키까지.
 */
enum class Terminology { Standard, Detective, DetectiveFull }

/** 안내 문장의 말투. Assistant = ~해요(조수체), Monologue = ~할까? · ~해 보자(탐정 독백체). 버튼 이름은 둘 다 같다. */
enum class VoiceTone { Assistant, Monologue }

/** 앱 설정. 앱 내부 `settings.json`. */
@kotlinx.serialization.Serializable
data class AppSettings(
    val themeId: String = "lilac-raven",
    val darkMode: DarkMode = DarkMode.System,
    /** 앱 아이콘 id (core:brand AppIcons). */
    val appIcon: String = "nib-flame-mono",
    val lastProjectId: String? = null,
    /**
     * 가린 프로젝트 id. 이 기기의 앱 설정에만 둔다(프로젝트 파일 · 내보낸 파일에는 들어가지 않음).
     * 서재 · 즐겨찾기에서 빠지고, 서재 패널 「가린 항목」에서 기기 잠금(지문 · PIN)으로만 열린다. 암호화는 아니다.
     */
    val hiddenProjects: List<String> = emptyList(),
    /** 용어 묶음. 처음 값 = 탐정(사용자 결정 2026-12-09, 시안 18). */
    val terminology: Terminology = Terminology.Detective,
    val voiceTone: VoiceTone = VoiceTone.Assistant,
)
