package app.civilight.pro.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.civilight.pro.core.model.ColorRoles
import app.civilight.pro.core.model.DarkMode
import app.civilight.pro.core.model.ThemeTokens

/**
 * Material 3 색 역할 밖의 Civilight 역할.
 * - [mark] 금색 = 표식(북마크 · 별표 · 고정)만. 동작에는 쓰지 않는다.
 * - [band]/[onBand] 반대 색 띠 = 장면 블록 · 사이드 패널 두 곳만.
 * - [hairline] 머리카락 선.
 */
@Immutable
data class CvColors(
    /** 강조(보라 등): 링크 · 각주 번호 · 화자 링 · 순간 표시처럼 작은 곳만. 주 버튼 · 선택은 colorScheme.primary(먹). */
    val accent: Color,
    val onAccent: Color,
    /** 고른 것의 옅은 면(보라 계열). */
    val accentContainer: Color,
    /** 남보라: 링크 · 각주 번호 · 관계 이름. */
    val link: Color,
    /** 링크를 누르는 동안의 옅은 면. */
    val linkContainer: Color,
    /** 라일락: 머리말 · 분류 칩 같은 보조 정보. */
    val subtle: Color,
    /** 고른 칩 · 고른 목록 행의 옅은 면. */
    val subtleContainer: Color,
    /** 은: 시각 · 분량 같은 메타. */
    val meta: Color,
    /** 발광: 순간 표시와 「쓰는 중」 구슬. */
    val glow: Color,
    /** 금: 표식 · 장식 글자와 아이콘. */
    val mark: Color,
    val onMark: Color,
    /** 금 머리카락 선 · 액자. */
    val markLine: Color,
    /** 금의 옅은 면(인포박스 머리). */
    val markContainer: Color,
    val band: Color,
    val onBand: Color,
    val onBandVariant: Color,
    /** 띠 위 강조: 지금 항목 · 링크 · 장 번호 · 아이콘. */
    val accentOnBand: Color,
    val linkOnBand: Color,
    val markOnBand: Color,
    val subtleOnBand: Color,
    /** 띠 위 지금 항목의 옅은 면. */
    val bandSelection: Color,
    val hairline: Color,
    val dark: Boolean,
)

/** 부분별 면: "surface" | "container" | "inverse" (테마 surfaceMap). */
@Immutable
data class CvSurfaces(private val map: Map<String, String>) {
    fun role(part: String): String = map[part] ?: "surface"
    val topBar get() = role("topBar")
    val navigation get() = role("navigation")
    val sceneBlock get() = role("sceneBlock")
    val card get() = role("card")
    val composer get() = role("composer")
    val infoboxHeader get() = role("infoboxHeader")
}

@Immutable
data class CvShapes(
    val small: Dp,
    val medium: Dp,
    val large: Dp,
    val blockScene: Dp,
    val blockNote: Dp,
)

val LocalCvColors = staticCompositionLocalOf<CvColors> { error("CivilightTheme 밖") }
val LocalCvSurfaces = staticCompositionLocalOf { CvSurfaces(emptyMap()) }
val LocalCvShapes = staticCompositionLocalOf { CvShapes(8.dp, 16.dp, 24.dp, 0.dp, 14.dp) }
/** 시스템 「애니메이션 삭제」(동작 줄이기)면 true. 모든 모션은 이것을 따른다. */
val LocalReducedMotion = staticCompositionLocalOf { false }

object Cv {
    val colors: CvColors @Composable get() = LocalCvColors.current
    val surfaces: CvSurfaces @Composable get() = LocalCvSurfaces.current
    val shapes: CvShapes @Composable get() = LocalCvShapes.current
    val reducedMotion: Boolean @Composable get() = LocalReducedMotion.current

    /** 부분 이름 → 배경색과 글자색. */
    @Composable
    fun surfaceColors(part: String): Pair<Color, Color> {
        val cs = MaterialTheme.colorScheme
        return when (surfaces.role(part)) {
            "inverse" -> colors.band to colors.onBand
            "container" -> cs.surfaceContainer to cs.onSurface
            else -> cs.surface to cs.onSurface
        }
    }
}


private fun ColorRoles.scheme(dark: Boolean): ColorScheme {
    val c = { v: Long -> Color(v.toInt()) }
    return if (dark) darkColorScheme(
        primary = c(primary), onPrimary = c(onPrimary), primaryContainer = c(primaryContainer), onPrimaryContainer = c(onPrimaryContainer),
        secondary = c(secondary), onSecondary = c(onSecondary), tertiary = c(tertiary), onTertiary = c(onTertiary),
        background = c(background), onBackground = c(onBackground), surface = c(surface), onSurface = c(onSurface),
        surfaceVariant = c(surfaceContainer), onSurfaceVariant = c(onSurfaceVariant),
        surfaceContainer = c(surfaceContainer), surfaceContainerLow = c(surface), surfaceContainerLowest = c(surface),
        surfaceContainerHigh = c(surfaceContainer), surfaceContainerHighest = c(surfaceContainer),
        outline = c(outline), outlineVariant = c(outlineVariant),
        inverseSurface = c(inverseSurface), inverseOnSurface = c(inverseOnSurface), inversePrimary = c(inversePrimary),
        secondaryContainer = c(primaryContainer), onSecondaryContainer = c(onPrimaryContainer),
        surfaceTint = c(primary),
    ) else lightColorScheme(
        primary = c(primary), onPrimary = c(onPrimary), primaryContainer = c(primaryContainer), onPrimaryContainer = c(onPrimaryContainer),
        secondary = c(secondary), onSecondary = c(onSecondary), tertiary = c(tertiary), onTertiary = c(onTertiary),
        background = c(background), onBackground = c(onBackground), surface = c(surface), onSurface = c(onSurface),
        surfaceVariant = c(surfaceContainer), onSurfaceVariant = c(onSurfaceVariant),
        surfaceContainer = c(surfaceContainer), surfaceContainerLow = c(surface), surfaceContainerLowest = c(surface),
        surfaceContainerHigh = c(surfaceContainer), surfaceContainerHighest = c(surfaceContainer),
        outline = c(outline), outlineVariant = c(outlineVariant),
        inverseSurface = c(inverseSurface), inverseOnSurface = c(inverseOnSurface), inversePrimary = c(inversePrimary),
        secondaryContainer = c(primaryContainer), onSecondaryContainer = c(onPrimaryContainer),
        surfaceTint = c(primary),
    )
}

/**
 * 앱 글꼴 자리. 안드로이드는 시스템 글꼴 그대로(명조 = 시스템 Serif, 한글은 Noto Serif CJK · 고딕 = 시스템 Sans).
 * 웹은 기기 글꼴을 못 쓰므로, 처음 그리기 전에 내려받은 글꼴을 여기에 넣는다(테마 「조용한 잉크」의 프리텐다드 · 나눔명조).
 */
object AppFonts {
    var serif: FontFamily = FontFamily.Serif
    var sans: FontFamily = FontFamily.SansSerif
}

/** 제목 = 명조, 본문 · UI = 고딕. */
val SerifFamily: FontFamily get() = AppFonts.serif
val SansFamily: FontFamily get() = AppFonts.sans

// 처음 쓸 때 만든다 — 웹이 글꼴 자리를 채운 뒤.
private val CvTypography by lazy { Typography().let { t ->
    t.copy(
        displaySmall = t.displaySmall.copy(fontFamily = SerifFamily, fontWeight = FontWeight.Bold),
        headlineLarge = t.headlineLarge.copy(fontFamily = SerifFamily, fontWeight = FontWeight.Bold),
        headlineMedium = t.headlineMedium.copy(fontFamily = SerifFamily, fontWeight = FontWeight.Bold, fontSize = 26.sp),
        headlineSmall = t.headlineSmall.copy(fontFamily = SerifFamily, fontWeight = FontWeight.Bold, fontSize = 22.sp),
        titleLarge = t.titleLarge.copy(fontFamily = SerifFamily, fontWeight = FontWeight.Bold, fontSize = 20.sp),
        titleMedium = t.titleMedium.copy(fontFamily = SansFamily, fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
        titleSmall = t.titleSmall.copy(fontFamily = SansFamily, fontWeight = FontWeight.SemiBold),
        bodyLarge = t.bodyLarge.copy(fontFamily = SansFamily, fontSize = 16.sp, lineHeight = 25.sp),
        bodyMedium = t.bodyMedium.copy(fontFamily = SansFamily, fontSize = 14.sp, lineHeight = 21.sp),
        bodySmall = t.bodySmall.copy(fontFamily = SansFamily),
        labelLarge = t.labelLarge.copy(fontFamily = SansFamily, fontWeight = FontWeight.SemiBold),
    )
} }

/** 원고 본문(대사 · 지침 · 장면) 글자. */
object ScriptText {
    val dialogue = TextStyle(fontFamily = SansFamily, fontSize = 16.sp, lineHeight = 25.sp)
    val direction = TextStyle(fontFamily = SansFamily, fontSize = 14.sp, lineHeight = 21.sp)
    val scene = TextStyle(fontFamily = SerifFamily, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
fun isDark(mode: DarkMode): Boolean = when (mode) {
    DarkMode.System -> isSystemInDarkTheme()
    DarkMode.Light -> false
    DarkMode.Dark -> true
}

@Composable
expect fun rememberSystemReducedMotion(): Boolean

/** 앱 테마. 테마 토큰을 바꾸면 재시작 없이 바로 바뀐다. */
@Composable
fun CivilightTheme(tokens: ThemeTokens, dark: Boolean, content: @Composable () -> Unit) {
    val roles = if (dark) tokens.dark else tokens.light
    val scheme = remember(tokens, dark) { roles.scheme(dark) }
    val cv = remember(tokens, dark) {
        val c = { v: Long -> Color(v.toInt()) }
        CvColors(
            accent = c(roles.accent), onAccent = c(roles.onAccent), accentContainer = c(roles.accentContainer),
            link = c(roles.link), linkContainer = c(roles.linkContainer),
            subtle = c(roles.subtle), subtleContainer = c(roles.subtleContainer),
            meta = c(roles.meta), glow = c(roles.glow),
            mark = c(roles.tertiary), onMark = c(roles.onTertiary), markLine = c(roles.markLine), markContainer = c(roles.markContainer),
            band = c(roles.inverseSurface), onBand = c(roles.inverseOnSurface),
            onBandVariant = c(roles.inverseOnSurface).copy(alpha = 0.68f),
            accentOnBand = c(roles.accentOnBand), linkOnBand = c(roles.linkOnBand),
            markOnBand = c(roles.markOnBand), subtleOnBand = c(roles.subtleOnBand), bandSelection = c(roles.bandSelection),
            hairline = c(roles.outlineVariant), dark = dark,
        )
    }
    val s = tokens.shape
    val shapes = remember(tokens) {
        Shapes(
            extraSmall = RoundedCornerShape((s.small / 2).dp),
            small = RoundedCornerShape(s.small.dp),
            medium = RoundedCornerShape(s.medium.dp),
            large = RoundedCornerShape(s.large.dp),
            extraLarge = RoundedCornerShape((s.large + 4).dp),
        )
    }
    val reduced = rememberSystemReducedMotion()
    CompositionLocalProvider(
        LocalCvColors provides cv,
        LocalCvSurfaces provides CvSurfaces(if (dark) tokens.surfaceDark else tokens.surfaceLight),
        LocalCvShapes provides CvShapes(s.small.dp, s.medium.dp, s.large.dp, s.blockScene.dp, s.blockNote.dp),
        LocalReducedMotion provides reduced,
    ) {
        MaterialTheme(colorScheme = scheme, typography = CvTypography, shapes = shapes, content = content)
    }
}
