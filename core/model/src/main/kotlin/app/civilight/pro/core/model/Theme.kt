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
    /** 강조색(링크 · 각주 번호 · 화자 링처럼 작은 곳만). 없으면 [primary]. 주 버튼 · 선택은 [primary]. */
    val accent: Long = primary,
    val onAccent: Long = onPrimary,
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

/** 앱 설정. 앱 내부 `settings.json`. */
@kotlinx.serialization.Serializable
data class AppSettings(
    val themeId: String = "lilac-raven",
    val darkMode: DarkMode = DarkMode.System,
    /** 앱 아이콘 id (core:brand AppIcons). */
    val appIcon: String = "nib-flame-mono",
    val lastProjectId: String? = null,
)
