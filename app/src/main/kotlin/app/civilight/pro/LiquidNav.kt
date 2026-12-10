package app.civilight.pro

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.navigation3.runtime.NavKey
import app.civilight.pro.core.effects.liquid.LiquidTransition
import app.civilight.pro.core.effects.liquid.LiquidTransitionKind
import app.civilight.pro.core.effects.liquid.LiquidTransitionState
import app.civilight.pro.core.navigation.ProjectKey
import app.civilight.pro.core.ui.Fx
import app.civilight.pro.feature.home.api.FavoritesKey
import app.civilight.pro.feature.home.api.HomeKey
import app.civilight.pro.feature.home.api.LibraryKey
import app.civilight.pro.feature.home.api.NotesKey
import app.civilight.pro.feature.home.api.OverviewKey
import app.civilight.pro.feature.mindmap.api.NodesKey
import app.civilight.pro.feature.scenario.api.ChapterKey
import app.civilight.pro.feature.scenario.api.ManuscriptKey
import app.civilight.pro.feature.wiki.api.WikiKey
import kotlinx.coroutines.flow.first

/*
 * 화면 전환을 한곳에서 고른다(탐정 시안 apply6.py TR_USE 「어디에 쓰나」).
 * - 장 넘기기 물결: 원고 장 → 장(다음 장 = 앞 960ms 위로, 이전 장 = 거꾸로 700ms 위에서 밀려 내려와 덮음)
 * - 수은 막: 사이드 패널의 같은 높이 목적지끼리(프로젝트 안 개요 · 원고 · 노드 · 위키 / 서재 패널 홈 · 서재 · 즐겨찾기 · 조사 노트).
 *   패널 차례에서 아래로 가면 앞 760ms, 위로 가면 반대 570ms
 * - 검은 태양은 기밀 서고 화면 안(봉인 → 서고)에서만 쓴다(feature:home HiddenContent).
 * - 그 밖(서재 → 개요, 조사 노트 카드 → 메모, 노드 → 문서 …)은 Material 기본(NavDisplay transitionSpec). 홈 「열기」는 HomeOpenHost.
 * 「큰 연출」을 끄거나 동작 줄이기면 모두 기본 전환.
 */

/** 고른 액체 전환. [forward] 거짓이면 같은 길을 거꾸로(짧은 길이). */
internal data class LiquidPick(val kind: LiquidTransitionKind, val forward: Boolean)

private val ProjectRoots = listOf(OverviewKey::class, ManuscriptKey::class, NodesKey::class, WikiKey::class)
private val LibraryRoots = listOf(HomeKey::class, LibraryKey::class, FavoritesKey::class, NotesKey::class)

/**
 * 맨 위 화면이 [from] → [to]로 바뀔 때 쓸 액체 전환(없으면 null = 기본 전환). 순수 함수.
 * @param pop 뒤로 가기로 바뀌었는지(뒤로는 수은 막을 쓰지 않음 — 패널로 고른 이동이 아님)
 * @param chapterIndex 장 id → 원고 안 차례(모르면 null)
 */
internal fun pickLiquid(from: NavKey, to: NavKey, pop: Boolean, chapterIndex: (projectId: String, chapterId: String) -> Int?): LiquidPick? {
    if (from == to) return null
    if (from is ChapterKey && to is ChapterKey) {
        if (from.projectId != to.projectId || from.chapterId == to.chapterId) return null
        val a = chapterIndex(from.projectId, from.chapterId)
        val b = chapterIndex(to.projectId, to.chapterId)
        return LiquidPick(LiquidTransitionKind.PageWave, forward = a == null || b == null || b > a)
    }
    if (pop) return null
    val pi = ProjectRoots.indexOf(from::class)
    val pj = ProjectRoots.indexOf(to::class)
    if (pi >= 0 && pj >= 0 && pi != pj && (from as ProjectKey).projectId == (to as ProjectKey).projectId) {
        return LiquidPick(LiquidTransitionKind.MercuryVeil, forward = pj > pi)
    }
    val li = LibraryRoots.indexOf(from::class)
    val lj = LibraryRoots.indexOf(to::class)
    if (li >= 0 && lj >= 0 && li != lj) return LiquidPick(LiquidTransitionKind.MercuryVeil, forward = lj > li)
    return null
}

/** 한 번 도는 액체 전환. [snapshot] = 나가는 화면을 찍어 둔 그림. */
private class LiquidRun(val pick: LiquidPick, val snapshot: ImageBitmap, val state: LiquidTransitionState)

/** 화면 칸(NavDisplay)을 찍어 두고 액체 전환을 돌리는 곳. 앱 껍데기에 하나. */
@Stable
internal class LiquidNavHost {
    private var run by mutableStateOf<LiquidRun?>(null)
    internal var layer: GraphicsLayer? = null
    internal var fx: Fx? = null

    /** NavDisplay가 이번 바뀜을 애니메이션 없이 바로 바꿔야 하는지(액체 전환이 대신 그림). */
    var instant by mutableStateOf(false)
        private set

    val running: Boolean get() = run != null

    /** 액체 전환을 쓸 수 있는지(큰 연출 켬 · 동작 줄이기 아님 · 찍을 층 있음 · 전환 중 아님). */
    fun canRun(): Boolean = fx?.live == true && layer != null && run == null

    /**
     * 지금 화면을 찍고 [apply](쌓인 화면 바꾸기)를 한 뒤 전환을 시작한다. 찍지 못하면 그냥 바꾼다.
     */
    suspend fun start(pick: LiquidPick, apply: () -> Unit) {
        val l = layer
        val shot = if (l != null && l.size != IntSize.Zero) runCatching { l.toImageBitmap() }.getOrNull() else null
        if (shot == null || fx?.live != true) { apply(); return }
        // 앞으로 = 찍은 그림(나감) 위로 새 화면(들어옴)이 드러남. 거꾸로 = 찍은 그림을 들어오는 칸에 두고 거두어 새 화면을 드러냄.
        val state = LiquidTransitionState(showingIncoming = !pick.forward).apply { if (pick.forward) forward() else back() }
        instant = true
        run = LiquidRun(pick, shot, state)
        apply()
    }

    internal fun finish() { run = null; instant = false }

    @Composable
    fun Host(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
        val latest by rememberUpdatedState(content)
        // 살아 있는 화면은 한 벌 — 전환 칸을 옮겨 다녀도 상태(스크롤 · 입력)가 그대로 남게.
        val live = remember { movableContentOf { latest() } }
        val l = rememberGraphicsLayer()
        layer = l
        val r = run
        LaunchedEffect(r) {
            if (r == null) return@LaunchedEffect
            snapshotFlow { r.state.running }.first { !it }
            finish()
        }
        Box(
            modifier.drawWithContent {
                l.record { this@drawWithContent.drawContent() }
                drawLayer(l)
            },
        ) {
            if (r == null) live()
            else {
                val f = fx
                val shot: @Composable () -> Unit = { Canvas(Modifier.fillMaxSize()) { drawImage(r.snapshot, dstSize = IntSize(size.width.toInt(), size.height.toInt()), dstOffset = IntOffset.Zero) } }
                LiquidTransition(
                    state = r.state,
                    kind = r.pick.kind,
                    modifier = Modifier.fillMaxSize(),
                    dark = f?.dark ?: false,
                    quality = f?.quality ?: app.civilight.pro.core.effects.EffectQuality.High,
                    reducedMotion = false,
                    outgoing = if (r.pick.forward) shot else live,
                    incoming = if (r.pick.forward) live else shot,
                )
            }
        }
    }
}
