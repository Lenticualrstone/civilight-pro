package app.civilight.pro.core.ui; import app.civilight.pro.core.jvm.*

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvColors
import app.civilight.pro.core.designsystem.CvTone
import app.civilight.pro.core.designsystem.Face
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.ProjectMark
import app.civilight.pro.core.designsystem.RowIcon
import app.civilight.pro.core.designsystem.toneOf
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.CategoryIcon
import app.civilight.pro.core.model.ColorValues
import app.civilight.pro.core.model.Portrait
import app.civilight.pro.core.model.ProjectMeta
import app.civilight.pro.core.model.WikiPage

/**
 * 한 프로젝트의 인물 색. 페이지에 정한 대표색(색상 블록이 먼저, 다음은 프로필에서 고른 색)이 있으면 그것, 없으면 만든 순서대로(id에 만든 때가 들어 있다) 네 색을 돌려 쓴다
 * (인물이 늘어도 앞사람의 색은 그대로). 프로젝트 설정에서 「인물 색」을 끄면 모두 회색.
 */
@Immutable
class Tones internal constructor(private val order: Map<String, Int>, private val own: Map<String, CvTone>, private val on: Boolean, private val c: CvColors) {
    /** [pageId] 인물의 색. null이거나 인물이 아니면 회색. */
    fun of(pageId: String?): CvTone = when {
        pageId == null || !on -> c.plain
        pageId in own -> own.getValue(pageId)
        else -> order[pageId]?.let(c::tone) ?: c.plain
    }
}

@Composable
fun rememberTones(store: ProjectStore): Tones {
    val pages by store.pages.collectAsState()
    val meta by store.meta.collectAsState()
    val c = Cv.colors
    val on = meta?.personColor != false
    return remember(pages, on, c) {
        val people = pages.filter { it.kind == Category.Character }.sortedBy { it.id }
        Tones(people.withIndex().associate { (i, p) -> p.id to i }, pages.mapNotNull { p -> ownTone(p, c)?.let { p.id to it } }.toMap(), on, c)
    }
}

/** 페이지에 정한 대표색: 색상 블록이 먼저, 다음은 프로필에서 고른 색. */
private fun ownTone(p: WikiPage, c: CvColors): CvTone? = p.shownAccent?.let { toneOf(it, c.dark) } ?: portraitTone(p.portrait?.color, c)

/** 프로필 그림. 사진이나 아이콘이 있으면 그것, 없으면 null(이름 첫 글자). */
@Composable
fun portraitContent(portrait: Portrait?, store: ProjectStore?, tone: CvTone, size: Dp): (@Composable () -> Unit)? =
    portraitContent(rememberProjectImage(store, portrait?.image, with(LocalDensity.current) { size.roundToPx() }), portrait?.icon, size)

private fun portraitContent(image: ImageBitmap?, icon: String?, size: Dp): (@Composable () -> Unit)? {
    return when {
        image != null -> ({ Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) })
        icon != null -> ({
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                androidx.compose.material3.Icon(PortraitIcons.vector(icon), null, Modifier.size(size * 0.5f), tint = Cv.colors.on)
            }
        })
        else -> null
    }
}

/** 페이지의 얼굴(동그라미). 사진 → 아이콘 → 이름 첫 글자. [ring] = 지금 화자. */
@Composable
fun PageFace(page: WikiPage, store: ProjectStore, tones: Tones, modifier: Modifier = Modifier, size: Dp = 36.dp, ring: Boolean = false) {
    val tone = tones.of(page.id)
    Face(page.title, tone, modifier, size, ring, photo = portraitContent(page.portrait, store, tone, size))
}

/** 페이지 종류의 아이콘. 기본 종류 「용어」는 파일에 책으로 적혀 있지만 책은 프로젝트의 그림이라 글줄로 그린다. */
fun kindIcon(c: Category): ImageVector = if (c.builtin && c.id == Category.Term && c.icon == CategoryIcon.Book) Ic.category(CategoryIcon.Generic) else Ic.category(c.icon)

/** 목록 줄의 앞자리: 인물(과 프로필이 있는 페이지)은 얼굴, 나머지는 종류 아이콘. 폭은 늘 [size]라 줄의 글이 가지런하다. */
@Composable
fun PageMark(page: WikiPage, store: ProjectStore, tones: Tones, modifier: Modifier = Modifier, size: Dp = 36.dp) {
    val meta by store.meta.collectAsState()
    if (page.kind == Category.Character || page.portrait != null) PageFace(page, store, tones, modifier, size)
    else KindMark(page, meta, modifier, size)
}

/**
 * 저장소를 열지 않고 그리는 앞자리: 여러 프로젝트의 페이지가 섞이는 목록(검색 결과 · 최근 페이지)에서. 모습은 위와 같다.
 * [meta] = 그 페이지의 프로젝트, [nth] = 인물의 만든 차례(`SearchHit.nth` · `RecentItem.nth`).
 */
@Composable
fun PageMark(page: WikiPage, meta: ProjectMeta, nth: Int, modifier: Modifier = Modifier, size: Dp = 36.dp) {
    if (page.kind != Category.Character && page.portrait == null) { KindMark(page, meta, modifier, size); return }
    val c = Cv.colors
    val tone = remember(page, nth, meta.personColor, c) { if (!meta.personColor) c.plain else ownTone(page, c) ?: if (nth >= 0) c.tone(nth) else c.plain }
    val image = rememberProjectImage(meta.id, page.portrait?.image, with(LocalDensity.current) { size.roundToPx() })
    Face(page.title, tone, modifier, size, photo = portraitContent(image, page.portrait?.icon, size))
}

@Composable
private fun KindMark(page: WikiPage, meta: ProjectMeta?, modifier: Modifier, size: Dp) = Box(modifier.size(size), contentAlignment = Alignment.Center) {
    RowIcon(meta?.categories?.firstOrNull { it.id == page.kind }?.let(::kindIcon) ?: Ic.category(page.kind))
}

/** 대표색 넷이 파일에 적히는 열쇠와 이름. */
internal val ToneKeys = listOf("violet", "slate", "amber", "teal")
internal val ToneNames = listOf("보라", "파랑", "모래", "청록")

/** 대표색 열쇠([Portrait.color])가 네 색 가운데 몇째인지. 넷이 아니거나 정하지 않았으면 null. */
fun coverTone(key: String?): Int? = when (key) {
    "violet", "plum" -> 0
    "slate", "ink" -> 1
    "amber", "rose" -> 2
    "teal", "olive" -> 3
    else -> null
}

/** 직접 고른 대표색. 열쇠 자리에 「#RRGGBB」로 적힌다. */
internal fun customColor(key: String?): Long? = key?.takeIf { it.startsWith("#") }?.let(ColorValues::parse)

/** 대표색 열쇠 → 화면의 색 한 벌. 정하지 않았거나 모르는 열쇠면 null. */
fun portraitTone(key: String?, c: CvColors): CvTone? = customColor(key)?.let { toneOf(it, c.dark) } ?: coverTone(key)?.let(c::tone)

/** 커버의 색을 정하지 않은 프로젝트의 색. id로 정해 두어 목록이 바뀌어도 그대로다. */
internal fun autoCoverTone(projectId: String): Int = (projectId.hashCode() and 0x7fffffff) % ToneKeys.size

/** 프로젝트의 네모 표지. 색은 커버의 대표색, 없으면 [autoCoverTone]. */
@Composable
fun ProjectFace(meta: ProjectMeta, modifier: Modifier = Modifier, size: Dp = 36.dp) {
    val c = Cv.colors
    val color = remember(meta.id, meta.cover?.color, c) { portraitTone(meta.cover?.color, c) ?: c.tone(autoCoverTone(meta.id)) }
    // 저장소는 열지 않는다 — 목록에 표지가 있다고 모든 프로젝트를 통째로 읽지 않게.
    val image = rememberProjectImage(meta.id, meta.cover?.image, with(LocalDensity.current) { size.roundToPx() })
    ProjectMark(meta.title, color, modifier, size, photo = portraitContent(image, meta.cover?.icon, size))
}
