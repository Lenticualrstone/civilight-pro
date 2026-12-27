package app.civilight.pro; import app.civilight.pro.core.jvm.*

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.navigation3.runtime.NavKey
import app.civilight.pro.core.navigation.Navigator
import app.civilight.pro.core.navigation.ProjectKey
import app.civilight.pro.feature.home.api.ArchiveKey
import app.civilight.pro.feature.home.api.HiddenKey
import app.civilight.pro.feature.home.api.HomeKey
import app.civilight.pro.feature.home.api.LibraryKey
import app.civilight.pro.feature.home.api.NotesKey
import app.civilight.pro.feature.home.api.OverviewKey
import app.civilight.pro.feature.home.api.ProjectSettingsKey
import app.civilight.pro.feature.home.api.SearchKey
import app.civilight.pro.feature.home.api.TrashKey
import app.civilight.pro.feature.home.api.UnreadKey
import app.civilight.pro.feature.mindmap.api.NodesKey
import app.civilight.pro.feature.mindmap.api.NoteMapKey
import app.civilight.pro.feature.scenario.api.ChapterKey
import app.civilight.pro.feature.scenario.api.ManuscriptKey
import app.civilight.pro.feature.settings.api.AboutKey
import app.civilight.pro.feature.settings.api.AppIconKey
import app.civilight.pro.feature.settings.api.FontKey
import app.civilight.pro.feature.settings.api.LicenseKey
import app.civilight.pro.feature.settings.api.LinkSettingsKey
import app.civilight.pro.feature.settings.api.SettingsKey
import app.civilight.pro.feature.settings.api.TermsKey
import app.civilight.pro.feature.settings.api.ThemeKey
import app.civilight.pro.feature.wiki.api.NoteKey
import app.civilight.pro.feature.wiki.api.PageKey
import app.civilight.pro.feature.wiki.api.WikiKey
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

/** 쌓인 화면을 글로 적는 법. 새 화면 키를 만들면 여기에도 더한다(빠지면 그 자리부터 되살아나지 않는다). */
private val PlaceJson = Json {
    ignoreUnknownKeys = true
    serializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            subclass(HomeKey::class); subclass(LibraryKey::class); subclass(SearchKey::class); subclass(HiddenKey::class); subclass(TrashKey::class)
            subclass(ArchiveKey::class); subclass(NotesKey::class); subclass(OverviewKey::class); subclass(ProjectSettingsKey::class)
            subclass(ManuscriptKey::class); subclass(ChapterKey::class); subclass(NodesKey::class); subclass(NoteMapKey::class)
            subclass(WikiKey::class); subclass(PageKey::class); subclass(NoteKey::class)
            subclass(SettingsKey::class); subclass(AppIconKey::class); subclass(TermsKey::class)
            subclass(ThemeKey::class); subclass(FontKey::class); subclass(LinkSettingsKey::class); subclass(AboutKey::class); subclass(LicenseKey::class)
            subclass(UnreadKey::class)
        }
    }
}

private val KeySerializer = kotlinx.serialization.PolymorphicSerializer(NavKey::class)

/** 자리 하나를 글로. 못 적으면 빈 글(거기서 끊긴다). */
private fun keyText(key: NavKey): String = runCatching { PlaceJson.encodeToString(KeySerializer, key) }.getOrDefault("")

/** 글 목록을 자리로. 읽지 못하는 것이 있으면 그 앞까지만, 맨 아래는 늘 메인 홈. */
private fun readKeys(texts: List<String?>): List<NavKey> {
    val keys = texts.map { t -> t?.let { runCatching { PlaceJson.decodeFromString(KeySerializer, it) }.getOrNull() } }.takeWhile { it != null }.filterNotNull()
    return if (keys.firstOrNull() == HomeKey) keys else listOf(HomeKey) + keys.filter { it != HomeKey }
}

private val PlaceSaver = listSaver<SnapshotStateList<NavKey>, String>(
    save = { list -> list.map(::keyText) },
    restore = { saved -> mutableStateListOf<NavKey>().apply { addAll(readKeys(saved)) } },
)

/**
 * 쌓인 화면. 맨 아래는 늘 메인 홈. 시스템이 앱을 거두었다가 되살리면 그때의 상태로,
 * 앱을 껐다 켜면 [kept](기기에 적어 둔 자리, [placeText])로 돌아온다. 되살린 것은 화면을 그리기 전에 [trimmed]로 거른다.
 */
@Composable
internal fun rememberPlaces(kept: () -> String?): SnapshotStateList<NavKey> =
    rememberSaveable(saver = PlaceSaver) { mutableStateListOf<NavKey>().apply { addAll(readPlace(kept())) } }

/** 잠긴 프로젝트의 자리부터 끊는다. [locked]가 null이면 무엇이 숨은 것인지 모른다는 뜻 — 프로젝트의 자리를 모두 끊는다. */
internal fun unlocked(stack: List<NavKey>, locked: Set<String>?): Int = stack.mapNotNullTo(HashSet()) { it.shows() }.let { all -> openable(stack, all, locked ?: all) }

/** 앱을 껐다 켜도 돌아올 자리를 글 하나로. 한 번만 쓰는 것(가리킬 블록 · 고를 카드 · 처음 커서)은 뗀다 — 다시 켤 때마다 거기로 끌려가지 않게. */
internal fun placeText(stack: List<NavKey>): String = PlaceJson.encodeToString(Texts, stack.map { keyText(it.lasting()) })

internal fun readPlace(text: String?): List<NavKey> = readKeys(text?.let { runCatching { PlaceJson.decodeFromString(Texts, it) }.getOrNull() }.orEmpty())

private val Texts = ListSerializer(String.serializer())

private fun NavKey.lasting(): NavKey = when (this) {
    is ChapterKey -> copy(focusBlockId = null)
    is NodesKey -> copy(focusPageId = null)
    is OverviewKey -> copy(focusSearch = false)
    is NoteKey -> copy(focusEnd = false)
    else -> this
}

/** 이 자리가 보여 주는 프로젝트([ProjectKey]가 아닌 검색 · 휴지통도 프로젝트 하나를 가리킬 수 있다). */
internal fun NavKey.shows(): String? = when (this) {
    is ProjectKey -> projectId
    is SearchKey -> projectId
    is TrashKey -> projectId
    else -> null
}

/** 열어도 되는 데까지의 수: 없어졌거나([alive]에 없음) 잠긴([locked]) 프로젝트의 자리부터 끊는다. 맨 아래 홈은 남는다. */
internal fun openable(stack: List<NavKey>, alive: Set<String>, locked: Set<String>): Int =
    stack.indexOfFirst { k -> k.shows()?.let { it !in alive || it in locked } == true }.let { if (it < 0) stack.size else maxOf(it, 1) }

/** [exists]가 아니라고 한 자리(지운 장 · 페이지 · 메모)부터 끊는다: 남는 맨 위가 살아 있는 가장 가까운 윗자리다. */
internal inline fun living(stack: List<NavKey>, exists: (NavKey) -> Boolean): Int =
    stack.indexOfFirst { !exists(it) }.let { if (it < 0) stack.size else maxOf(it, 1) }

internal class StackNavigator(private val stack: MutableList<NavKey>) : Navigator {
    override val current: NavKey get() = stack.last()

    override fun go(key: NavKey) { if (stack.last() != key) stack.add(key) }
    override fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    override fun replace(key: NavKey) { if (stack.size > 1) stack[stack.lastIndex] = key else stack.add(key) }
    override fun toHome() = keep(1)
    override fun toLibrary() { keep(1); stack.add(LibraryKey) }

    /**
     * 사이드바의 목적지: 뒤로 가면 늘 그 프로젝트의 홈(프로젝트 밖이면 메인 홈)이 나오게 그 위에 하나만 쌓는다.
     */
    override fun switchTo(key: NavKey) {
        if (key == HomeKey) return toHome()
        val project = (key as? ProjectKey)?.projectId ?: project(stack)
        if (project == null) { keep(1); stack.add(key); return }
        val home = OverviewKey(project)
        val at = stack.indexOfFirst { it is OverviewKey && it.projectId == project }
        if (at >= 0) keep(at + 1)
        else {
            val first = stack.indexOfFirst { it is ProjectKey }
            if (first > 0) keep(first)
            else while (stack.size > 1 && stack.last() != LibraryKey) stack.removeAt(stack.lastIndex)
            stack.add(home)
        }
        if (key is OverviewKey) stack[stack.lastIndex] = key else stack.add(key)
    }

    private fun keep(count: Int) { while (stack.size > count) stack.removeAt(stack.lastIndex) }
}

/** 지금 들어와 있는 프로젝트(설정 · 메모처럼 프로젝트 위에 띄운 화면이어도). */
internal fun project(stack: List<NavKey>): String? = (stack.lastOrNull { it is ProjectKey } as? ProjectKey)?.projectId
