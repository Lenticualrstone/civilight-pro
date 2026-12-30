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

// ─────────────────────────── 설정 › 화면 효과 (2026-12-09, 탐정 시안 7–9판) ───────────────────────────
// 저장 이름은 @SerialName으로 고정한다(코드 이름을 바꿔도 settings.json이 그대로 읽히게).

/** 창 · 시트를 열 때 뒤 화면 처리. 처음 값 = 어둡게만(흐림 없음, 가장 가벼움). */
@kotlinx.serialization.Serializable
enum class BackdropMode {
    @kotlinx.serialization.SerialName("dim") Dim,
    @kotlinx.serialization.SerialName("blur") Blur,
    @kotlinx.serialization.SerialName("frost") Frost,
}

/** 서리유리 세기(서리유리일 때만). 시안 값: 강하게 종이 44% · 흐림 10px / 적당히 34% · 6px / 약하게 24% · 4px. */
@kotlinx.serialization.Serializable
enum class FrostLevel {
    @kotlinx.serialization.SerialName("strong") Strong,
    @kotlinx.serialization.SerialName("medium") Medium,
    @kotlinx.serialization.SerialName("weak") Weak,
}

/** 연결 줄 두께(추리 보드 · 사건 해결). 쉬는 굵기는 같고 부푸는 몫만 0.4 · 1 · 2.1배. */
@kotlinx.serialization.Serializable
enum class LinkWidth {
    @kotlinx.serialization.SerialName("thin") Thin,
    @kotlinx.serialization.SerialName("normal") Normal,
    @kotlinx.serialization.SerialName("thick") Thick;

    /** 부푸는 몫 배율(시안 `LKF`). */
    val swell: Float get() = when (this) { Thin -> 0.4f; Normal -> 1f; Thick -> 2.1f }
}

/** 연출 품질. 낮음 = 발열 · 배터리 절약. */
@kotlinx.serialization.Serializable
enum class EffectQuality {
    @kotlinx.serialization.SerialName("high") High,
    @kotlinx.serialization.SerialName("medium") Medium,
    @kotlinx.serialization.SerialName("low") Low,
}

/**
 * 주사율 고르기(설정 › 화면 효과). 저장은 숫자(fps)로 한다 — 모르는 값이 와도 설정 전체를 잃지 않게 enum 대신 Int.
 * 읽을 때 [stage] · [transition]으로 고를 수 있는 값 중 가장 가까운 것으로 맞춘다.
 */
object FrameRates {
    /** 「평소 무대 주사율」 — 모래시계 · 현상 액자 · 금 리본. */
    val STAGE = listOf(30, 60, 120)
    /** 「전환 주사율」 — 전환 · 녹음 · 봉인 · 순간 효과가 도는 동안. */
    val TRANSITION = listOf(60, 120)
    const val STAGE_DEFAULT = 60
    const val TRANSITION_DEFAULT = 120

    fun stage(v: Int): Int = nearest(v, STAGE)
    fun transition(v: Int): Int = nearest(v, TRANSITION)

    private fun nearest(v: Int, choices: List<Int>): Int = choices.minBy { kotlin.math.abs(it - v) }
}

/** 홈 배치: 전체 화면(무대가 화면 끝까지, 시스템 바 투명) / 무대 안(앱 막대 아래 먹 카드). */
@kotlinx.serialization.Serializable
enum class HomeLayout {
    @kotlinx.serialization.SerialName("full") FullScreen,
    @kotlinx.serialization.SerialName("stage") Stage,
}

/** 홈 보기: 모래시계 / 현상 액자(맑은 아크릴 두 장 사이의 표지 그림). */
@kotlinx.serialization.Serializable
enum class HomeView {
    @kotlinx.serialization.SerialName("hourglass") Hourglass,
    @kotlinx.serialization.SerialName("frame") Frame,
}

/** 색 고르기의 직접 고르기 방식. 막대 = 색상 · 채도 · 밝기 막대 셋, 판 = 채도 × 밝기 네모 판 + 색상 막대. 앱 전체에서 하나로 기억. */
@kotlinx.serialization.Serializable
enum class ColorPickerMode {
    @kotlinx.serialization.SerialName("bars") Bars,
    @kotlinx.serialization.SerialName("board") Board,
}

/** 원고 글꼴(설정 › 원고 글꼴). 기본 = 테마의 본문 글꼴. */
@kotlinx.serialization.Serializable
enum class ScriptFont {
    @kotlinx.serialization.SerialName("default") Default,
    @kotlinx.serialization.SerialName("serif") Serif,
    @kotlinx.serialization.SerialName("device") Device,
}

/** 배경 빛의 색: 책의 색 / 일곱 색 / 끄기. */
@kotlinx.serialization.Serializable
enum class LightColor {
    @kotlinx.serialization.SerialName("book") Book,
    @kotlinx.serialization.SerialName("spectrum") Spectrum,
    @kotlinx.serialization.SerialName("off") Off,
}

/**
 * 앱 설정. 앱 내부 `settings.json`.
 * 새 칸은 모두 기본값이 있어 옛 settings.json(0.3.0.0까지)이 그대로 읽힌다 — 없는 칸은 처음 값.
 * 파일에서 읽는 일(칸마다 따로 · 한 번 옮김)은 core:format `SettingsText`. 새 설치의 처음 값은 [fresh].
 * 옛 칸(홈 보기 · 연출 · 말투 등)은 화면에서 사라져도 지우지 않는다.
 */
@kotlinx.serialization.Serializable
data class AppSettings(
    val themeId: String = "lilac-raven",
    val darkMode: DarkMode = DarkMode.System,
    /** 앱 아이콘 id (core:brand AppIcons). 처음 값 = 열리는 책(1.0부터). */
    val appIcon: String = "book",
    val lastProjectId: String? = null,
    /**
     * 가린 프로젝트 id. 이 기기의 앱 설정에만 둔다(프로젝트 파일 · 내보낸 파일에는 들어가지 않음).
     * 서재 · 즐겨찾기에서 빠지고, 서재 패널 「가린 항목」에서 기기 잠금(지문 · PIN)으로만 열린다. 암호화는 아니다.
     */
    val hiddenProjects: List<String> = emptyList(),
    /** 설정 파일을 잃어 있던 프로젝트를 모두 [hiddenProjects]에 넣은 뒤, 아직 하나도 다시 보이게 하지 않았다. */
    val hiddenLost: Boolean = false,
    /** 용어 묶음. 처음 값 = 누구나 아는 앱 말(1.0부터). 옛 설정은 [design]으로 한 번 옮긴다. */
    val terminology: Terminology = Terminology.Standard,
    val voiceTone: VoiceTone = VoiceTone.Assistant,

    // ── 화면 효과(0.4.0.0) ──
    val backdrop: BackdropMode = BackdropMode.Dim,
    val frostLevel: FrostLevel = FrostLevel.Medium,
    val linkWidth: LinkWidth = LinkWidth.Normal,
    /** 큰 연출(봉인 · 모래시계 · 금 리본 · 액체 은 전환). 끄면 끝 그림 · Material 기본 전환. */
    val bigEffects: Boolean = true,
    val effectQuality: EffectQuality = EffectQuality.High,
    /** 평소 무대 주사율(fps, [FrameRates.STAGE]). 옛 파일(0.4.0.1까지)에는 없어 처음 값. */
    val stageFps: Int = FrameRates.STAGE_DEFAULT,
    /** 전환 주사율(fps, [FrameRates.TRANSITION]). 옛 파일(0.4.0.1까지)에는 없어 처음 값. */
    val transitionFps: Int = FrameRates.TRANSITION_DEFAULT,
    /** 자동 해상도 조절 — 끄면 연출 품질 해상도 그대로(끊겨도 · 뜨거워져도 내리지 않음). 옛 파일(0.4.0.3까지)에는 없어 처음 값. */
    val autoScale: Boolean = true,
    /** 유리 맑게 — 유리 몸의 뒤 빛 · 무지개 분산을 뺀다. 거짓 = 빛 머금은 유리(0.4.0.3까지의 모습). */
    val clearGlass: Boolean = false,
    /** 기울이면 따라 움직임(자이로). */
    val tiltFollow: Boolean = true,
    val homeLayout: HomeLayout = HomeLayout.FullScreen,
    /** 처음 값 = 현상 액자(0.4.0.4부터, 새로 설치할 때만 — 설정 파일에 이미 적힌 값은 그대로). */
    val homeView: HomeView = HomeView.Frame,
    /**
     * 홈 순서: 즐겨찾기 프로젝트 id를 사용자가 정한 차례로. 기기마다 다를 수 있어 이 기기 설정에 둔다(`.cvlt`에는 넣지 않음).
     * 여기 없는 즐겨찾기는 뒤에 붙는다([HomeOrder.arrange]). 즐겨찾기 표시 자체는 프로젝트의 `favorite`.
     */
    val homeOrder: List<String> = emptyList(),
    /** 색 고르기의 마지막 직접 고르기 방식(앱 전체 하나). */
    val colorPickerMode: ColorPickerMode = ColorPickerMode.Bars,

    // ── 새 디자인(0.6) ──
    /**
     * 이 설정이 어느 디자인까지 옮겨졌는지. 0 = 옛 파일(0.5.0.0까지는 이 칸이 없음).
     * [DESIGN]보다 작으면 읽을 때 한 번 옮기고 [DESIGN]으로 적는다. 여기 처음 값은 0이어야 한다(없는 칸 = 아직 안 옮김).
     */
    val design: Int = 0,
    val scriptFont: ScriptFont = ScriptFont.Default,
    /** 배경 빛. */
    val light: LightColor = LightColor.Book,
    /** 웹 버전 주소 안내를 본 적이 있는지. */
    val webAddressSeen: Boolean = false,
    /** 사이드바에서 원고를 펼쳐 두었는지. */
    val sideChapters: Boolean = true,
    /** 사이드바에서 위키를 펼쳐 두었는지. */
    val sideWiki: Boolean = false,
    /** 사이드바에서 즐겨찾기를 펼쳐 두었는지. */
    val sideStars: Boolean = true,
    /** 펼친 화면에서 사이드바를 접어 두었는지. */
    val sideShut: Boolean = false,
) {
    companion object {
        /** 지금 디자인 번호([design]). */
        const val DESIGN = 6

        /** 새 설치의 처음 값(옮길 것이 없음). */
        fun fresh() = AppSettings(design = DESIGN)
    }
}

/** 홈 순서 정하기(순수 함수 — 화면 · 테스트 공용). */
object HomeOrder {
    /**
     * [ids](홈에 뜰 즐겨찾기 프로젝트)를 [order] 차례로 앞에, [order]에 없는 것은 [recent](최근 수정 시각, 클수록 앞) 순으로 뒤에 둔다.
     * [order]에 있지만 [ids]에 없는 id(즐겨찾기 해제 · 지운 · 가린 프로젝트)는 무시한다.
     */
    fun arrange(ids: List<String>, order: List<String>, recent: (String) -> Long = { 0L }): List<String> {
        val set = ids.toSet()
        val head = order.distinct().filter { it in set }
        val rest = ids.filter { it !in head }.sortedByDescending(recent)
        return head + rest
    }

    /**
     * 저장할 차례: [saved]에서 즐겨찾기가 아닌 id(해제 · 지움)는 버리고, 가린 · 보관한 즐겨찾기([favorites]에는 있고 [shown]에는 없음)는
     * 자리를 지킨 채 남기고, 처음 보는 [shown](새 즐겨찾기)은 맨 뒤에 붙인다(여럿이면 [recent] 큰 것부터).
     * 홈에 보이는 차례는 결과에서 [shown]만 거른 것 = [arrange]와 같다.
     */
    fun normalize(saved: List<String>, favorites: Collection<String>, shown: List<String>, recent: (String) -> Long = { 0L }): List<String> {
        val fav = favorites.toSet()
        val keep = saved.distinct().filter { it in fav }
        val add = shown.filter { it !in keep }.sortedByDescending(recent)
        return keep + add
    }

    /** [id]를 [delta]칸(앞 = 음수) 옮긴다. 끝을 넘으면 끝에 멈춘다. 없는 id면 그대로. */
    fun move(order: List<String>, id: String, delta: Int): List<String> {
        val from = order.indexOf(id)
        if (from < 0) return order
        return moveTo(order, from, (from + delta).coerceIn(0, order.lastIndex))
    }

    /** [from] 자리의 것을 빼서 [to] 자리에 넣는다(끌어 놓기). 범위 밖이면 그대로. */
    fun moveTo(order: List<String>, from: Int, to: Int): List<String> {
        if (from !in order.indices || to !in order.indices || from == to) return order
        val m = order.toMutableList()
        m.add(to, m.removeAt(from))
        return m
    }

    /** 빼기(즐겨찾기에서 빼기). 되돌리기는 뺀 자리([index])에 다시 넣는다. */
    fun remove(order: List<String>, id: String): List<String> = order.filter { it != id }

    /** 되돌리기: [id]를 [index] 자리에(넘으면 끝에) 다시 넣는다. 이미 있으면 그 자리로 옮긴다. */
    fun insert(order: List<String>, id: String, index: Int): List<String> {
        val m = order.filter { it != id }.toMutableList()
        m.add(index.coerceIn(0, m.size), id)
        return m
    }
}
