package app.civilight.pro.core.designsystem

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.civilight.pro.core.model.ColorRoles
import app.civilight.pro.core.model.DarkMode
import app.civilight.pro.core.model.ThemeTokens

/**
 * 색(시안 1쪽 「색」). 화면은 흑백이고, 색은 뜻이 있는 작은 곳에만 쓴다.
 * 대비는 글자 4.5:1, 테두리 3:1 이상 — 불러온 테마도 여기서 맞춘다.
 */
@Immutable
data class CvColors(
    /** 화면의 바닥(펼친 화면에서는 흰 종이). */
    val bg: Color,
    /** 관계도 판. */
    val side: Color,
    /** 옅은 면: 사이드바 · 카드 · 보조 버튼 · 칩 · 펼친 화면의 바닥. */
    val fill: Color,
    /** 면을 누르는 동안. */
    val press: Color,
    /** 목록에서 고른 줄. */
    val sel: Color,
    /** 면 위에서 고른 줄(사이드바). */
    val pick: Color,
    /** 시트 · 확인 창. */
    val sheet: Color,
    /** 메뉴 · 떠 있는 막대. */
    val menu: Color,
    /** 줄 사이의 옅은 선. */
    val line: Color,
    /** 입력란 · 관계도 카드 · 묶음 제목 위의 선. */
    val edge: Color,
    /** 본문 글자이자 주 버튼의 바탕. */
    val on: Color,
    /** 설명 · 날짜 · 개수. */
    val sub: Color,
    /** 주 버튼 위의 글자. */
    val inv: Color,
    /** 지금 화자 · 커서 · 포커스 · 고른 카드. */
    val accent: Color,
    /** 페이지 링크 · 각주. */
    val link: Color,
    /** 즐겨찾기 별. */
    val gold: Color,
    /** 삭제 · 오류. */
    val danger: Color,
    /** 인물 색 네 벌. 대표색을 정하지 않은 인물이 차례로 받는다. */
    val tones: List<CvTone>,
    /** 시트 · 확인 창 뒤의 막. */
    val scrim: Color,
    val dark: Boolean,
) {
    /** 색이 없는 인물 · 인물이 아닌 것. */
    val plain: CvTone get() = CvTone(fill, sub)
    fun tone(index: Int): CvTone = if (index < 0) plain else tones[index % tones.size]

    // ── 옛 것(옮기는 동안만) ──
    val onAccent get() = inv
    val accentContainer get() = sel
    val linkContainer get() = fill
    val subtle get() = sub
    val subtleContainer get() = fill
    val meta get() = sub
    val glow get() = accent
    val mark get() = gold
    val onMark get() = inv
    val markLine get() = line
    val markContainer get() = fill
    val band get() = fill
    val onBand get() = on
    val onBandVariant get() = sub
    val accentOnBand get() = accent
    val linkOnBand get() = link
    val markOnBand get() = gold
    val subtleOnBand get() = sub
    val bandSelection get() = pick
    val hairline get() = line
}

private fun argb(v: Long) = Color(v.toInt())

private val LightTones = listOf(
    CvTone(Color(0xFFE6E1F8), Color(0xFF4B3AA6)), CvTone(Color(0xFFDDE3F5), Color(0xFF2F4F9E)),
    CvTone(Color(0xFFEDE5D8), Color(0xFF7A5518)), CvTone(Color(0xFFDCEAE4), Color(0xFF1E6650)),
)
private val DarkTones = listOf(
    CvTone(Color(0xFF3A3260), Color(0xFFC4B8F4)), CvTone(Color(0xFF2B3860), Color(0xFFA9C1F5)),
    CvTone(Color(0xFF453A28), Color(0xFFE3C48F)), CvTone(Color(0xFF24443A), Color(0xFF93D6BD)),
)

/** 테마 파일의 역할 → 화면의 색. 파일에 없는 면(누름 · 선택 · 메뉴)은 [ColorRoles.surfaceContainer]와 글자색 사이에서 만든다. */
internal fun cvColors(r: ColorRoles, dark: Boolean): CvColors {
    // 라이트는 종이(surface)가 바탕보다 희고, 다크는 바탕이 더 어둡다. 화면의 바닥은 늘 둘 가운데 끝 쪽.
    val bg = argb(if (dark) r.background else r.surface)
    val side = argb(if (dark) r.surface else r.background)
    val fill = argb(r.surfaceContainer)
    val on = argb(r.onSurface)
    val press = mix(fill, on, 0.075f)
    fun text(v: Long) = ensureContrast(ensureContrast(argb(v), bg, on, 4.5f), fill, on, 4.5f)
    return CvColors(
        bg = bg, side = side, fill = fill, press = press,
        sel = mix(fill, on, 0.039f),
        pick = if (dark) press else bg,
        sheet = if (dark) side else bg,
        menu = if (dark) mix(fill, on, 0.039f) else bg,
        line = press,
        edge = ensureContrast(argb(r.outline), bg, on, 3.2f),
        on = on, sub = text(r.onSurfaceVariant), inv = argb(r.onPrimary).let { if (contrast(it, on) >= 4.5f) it else bg },
        accent = text(r.accent), link = text(r.link), gold = text(r.tertiary),
        danger = if (dark) Color(0xFFF2B8B5) else Color(0xFFB3261E),
        tones = if (dark) DarkTones else LightTones,
        scrim = Color(0x66000000), dark = dark,
    )
}

/** 글꼴 자리. 안드로이드는 앱에 든 프리텐다드와 기기 글꼴, 웹은 처음 그리기 전에 내려받은 글꼴([platformFonts]). */
@Immutable
data class CvFonts(
    /** 기본: 프리텐다드. */
    val ui: FontFamily,
    /** 세리프: 대사와 본문에만. */
    val serif: FontFamily,
    /** 기기에서 고른 글꼴. */
    val device: FontFamily,
)

/** 글꼴 고르기(설정 › 글꼴). */
enum class CvFontChoice { Default, Serif, Device }

/** 글자 여덟 단계(시안 1쪽 「글자」). 가장 작은 글자는 13. */
@Immutable
class CvType(ui: FontFamily, script: FontFamily) {
    private val base = TextStyle(
        fontFamily = ui,
        // 어절 단위로 줄을 바꾸고, 줄 높이의 가운데에 글을 놓는다.
        lineBreak = LineBreak(LineBreak.Strategy.HighQuality, LineBreak.Strictness.Strict, LineBreak.WordBreak.Phrase),
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )

    /** 28/36 · 페이지 제목. */
    val title = base.copy(fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.02).em)
    /** 22/29 · 시트 · 확인 창 · 빈 화면. */
    val heading = base.copy(fontSize = 22.sp, lineHeight = 29.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.02).em)
    /** 16/24 · 묶음 제목 · 접은 화면의 위 막대. */
    val section = base.copy(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold)
    /** 17/28 · 대사 · 위키 본문 · 입력란. */
    val body = base.copy(fontFamily = script, fontSize = 17.sp, lineHeight = 28.sp)
    /** 17/28 굵게 · 장면. */
    val scene = body.copy(fontWeight = FontWeight.SemiBold)
    /** 15/24 · 지침 · 긴 설명. */
    val direction = base.copy(fontFamily = script, fontSize = 15.sp, lineHeight = 24.sp)
    /** 15/24 · 앱이 하는 설명(글꼴을 바꿔도 화면 글꼴). */
    val note = base.copy(fontSize = 15.sp, lineHeight = 24.sp)
    /** 15/22 · 목록 줄 · 메뉴 · 칩 · 보조 버튼. */
    val item = base.copy(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
    /** 15/22 굵게 · 주 버튼 · 고른 줄. */
    val strong = item.copy(fontWeight = FontWeight.SemiBold)
    /** 15/22 보통 · 글자 버튼 · 속성. */
    val plain = item.copy(fontWeight = FontWeight.Normal)
    /** 13/18 · 날짜 · 개수 · 둘째 줄. */
    val caption = base.copy(fontSize = 13.sp, lineHeight = 18.sp)
    /** 입력란의 글(글꼴은 화면 글꼴 17/28). */
    val input = base.copy(fontSize = 17.sp, lineHeight = 28.sp)

    internal val material = Typography().let { t ->
        t.copy(
            displayLarge = title, displayMedium = title, displaySmall = title, headlineLarge = title, headlineMedium = title, headlineSmall = heading,
            titleLarge = heading, titleMedium = section, titleSmall = strong, bodyLarge = body, bodyMedium = direction, bodySmall = caption,
            labelLarge = item, labelMedium = caption, labelSmall = caption,
        )
    }
}

/**
 * 창의 크기로 정하는 틀(시안 1쪽 「화면 틀」 · 13쪽 「창의 크기」). 기기 이름이 아니라 앱이 받은 창으로 본다.
 */
@Immutable
data class CvFrame(val width: Dp, val height: Dp) {
    /** 펼친 화면: 사이드바가 늘 보이고 본문은 흰 종이. */
    val wide: Boolean get() = width >= 840.dp
    /** 600–839: 한 칸, 시트는 가운데 640까지. */
    val medium: Boolean get() = width >= 600.dp && !wide
    val compact: Boolean get() = width < 600.dp
    /** 접은 화면을 가로로: 입력 막대를 한 줄로. */
    val short: Boolean get() = height < 480.dp
    val gutter: Dp get() = if (wide) 48.dp else if (medium) 36.dp else 24.dp
}

val LocalCvColors = staticCompositionLocalOf<CvColors> { error("CivilightTheme 밖") }
val LocalCvType = staticCompositionLocalOf<CvType> { error("CivilightTheme 밖") }
val LocalCvFrame = staticCompositionLocalOf { CvFrame(475.dp, 751.dp) }
/** 본문의 좌우 여백. 나란한 두 칸(32) · 사이드 보기(16) 안에서는 그 칸이 바꿔 준다. */
val LocalCvGutter = staticCompositionLocalOf<Dp?> { null }
/** 시스템 「애니메이션 삭제」(동작 줄이기)면 true. 모든 움직임은 이것을 따른다. */
val LocalReducedMotion = staticCompositionLocalOf { false }

object Cv {
    val colors: CvColors @Composable get() = LocalCvColors.current
    val type: CvType @Composable get() = LocalCvType.current
    val frame: CvFrame @Composable get() = LocalCvFrame.current
    val gutter: Dp @Composable get() = LocalCvGutter.current ?: LocalCvFrame.current.gutter
    val reducedMotion: Boolean @Composable get() = LocalReducedMotion.current
    /** 한 줄이 길어지지 않게: 본문의 가장 넓은 폭. */
    val readable = 680.dp

    // ── 옛 것(옮기는 동안만) ──
    val surfaces = CvSurfaces()
    val shapes = CvShapes()

    @Composable
    fun surfaceColors(part: String): Pair<Color, Color> = colors.bg to colors.on
}

private fun CvColors.scheme(): ColorScheme {
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = on, onPrimary = inv, primaryContainer = sel, onPrimaryContainer = on, inversePrimary = edge,
        secondary = on, onSecondary = inv, secondaryContainer = sel, onSecondaryContainer = on,
        tertiary = gold, onTertiary = inv, tertiaryContainer = fill, onTertiaryContainer = on,
        background = bg, onBackground = on, surface = bg, onSurface = on, surfaceVariant = fill, onSurfaceVariant = sub, surfaceTint = on,
        surfaceBright = bg, surfaceDim = fill, surfaceContainerLowest = bg, surfaceContainerLow = sheet, surfaceContainer = menu,
        surfaceContainerHigh = sheet, surfaceContainerHighest = fill,
        inverseSurface = on, inverseOnSurface = inv, outline = edge, outlineVariant = line, scrim = Color.Black,
        error = danger, onError = inv, errorContainer = fill, onErrorContainer = danger,
    )
}

private val PartShapes = Shapes(
    extraSmall = RoundedCornerShape(16.dp), small = RoundedCornerShape(16.dp), medium = RoundedCornerShape(24.dp),
    large = RoundedCornerShape(28.dp), extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun isDark(mode: DarkMode): Boolean = when (mode) {
    DarkMode.System -> isSystemInDarkTheme()
    DarkMode.Light -> false
    DarkMode.Dark -> true
}

/** 앱 테마. 테마 · 글꼴 · 밝기를 바꾸면 다시 켜지 않고 바로 바뀐다. */
@Composable
fun CivilightTheme(tokens: ThemeTokens, dark: Boolean, font: CvFontChoice = CvFontChoice.Default, fonts: CvFonts = platformFonts(), content: @Composable () -> Unit) {
    val colors = remember(tokens, dark) { cvColors(if (dark) tokens.dark else tokens.light, dark) }
    val scheme = remember(colors) { colors.scheme() }
    val type = remember(font, fonts) {
        when (font) {
            CvFontChoice.Default -> CvType(fonts.ui, fonts.ui)
            CvFontChoice.Serif -> CvType(fonts.ui, fonts.serif)
            CvFontChoice.Device -> CvType(fonts.device, fonts.device)
        }
    }
    val window = LocalWindowInfo.current.containerSize
    val frame = with(LocalDensity.current) { CvFrame(window.width.toDp(), window.height.toDp()) }
    val press = remember(colors) { CvIndication(colors.on, 0.075f, 0.035f) }
    val selection = remember(colors) { TextSelectionColors(colors.accent, colors.accent.copy(alpha = 0.24f)) }
    MaterialTheme(colorScheme = scheme, typography = type.material, shapes = PartShapes) {
        CompositionLocalProvider(
            LocalCvColors provides colors,
            LocalCvType provides type,
            LocalCvFrame provides frame,
            LocalReducedMotion provides rememberSystemReducedMotion(),
            LocalIndication provides press,
            LocalTextSelectionColors provides selection,
            LocalContentColor provides colors.on,
            LocalTextStyle provides type.item.copy(color = Color.Unspecified),
            content = content,
        )
    }
}
