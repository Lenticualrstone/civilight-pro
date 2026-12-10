package app.civilight.pro.core.data

import app.civilight.pro.core.format.CvltJson
import app.civilight.pro.core.format.Vfs
import app.civilight.pro.core.model.AppSettings
import app.civilight.pro.core.model.DarkMode
import app.civilight.pro.core.model.ThemeTokens
import app.civilight.pro.core.plugin.ThemeParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 앱 설정(`files/settings.json`). 처음 화면이 깜빡이지 않게 생성할 때 바로 읽는다. */
class SettingsRepository internal constructor(storage: AppStorage, private val scope: CoroutineScope) {
    private val files: Vfs = storage.files
    private val _settings = MutableStateFlow(
        runCatching { CvltJson.decodeFromString(AppSettings.serializer(), files.readText(FILE)) }.getOrDefault(AppSettings())
    )
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    fun update(change: (AppSettings) -> AppSettings) {
        _settings.update(change)
        val snapshot = _settings.value
        scope.launch(Io) { runCatching { files.writeAtomic(FILE, CvltJson.encodeToString(AppSettings.serializer(), snapshot)) } }
    }

    private companion object {
        const val FILE = "settings.json"
    }

    fun setTheme(id: String) = update { it.copy(themeId = id) }
    fun setDarkMode(mode: DarkMode) = update { it.copy(darkMode = mode) }
    fun setAppIcon(id: String) = update { it.copy(appIcon = id) }
    fun setTerminology(t: app.civilight.pro.core.model.Terminology) = update { it.copy(terminology = t) }
    fun setVoiceTone(t: app.civilight.pro.core.model.VoiceTone) = update { it.copy(voiceTone = t) }
    fun setLastProject(id: String?) = update { it.copy(lastProjectId = id) }

    // ── 설정 › 화면 효과 ──
    fun setBackdrop(m: app.civilight.pro.core.model.BackdropMode) = update { it.copy(backdrop = m) }
    fun setFrostLevel(l: app.civilight.pro.core.model.FrostLevel) = update { it.copy(frostLevel = l) }
    fun setLinkWidth(w: app.civilight.pro.core.model.LinkWidth) = update { it.copy(linkWidth = w) }
    fun setBigEffects(on: Boolean) = update { it.copy(bigEffects = on) }
    fun setEffectQuality(q: app.civilight.pro.core.model.EffectQuality) = update { it.copy(effectQuality = q) }
    fun setStageFps(fps: Int) = update { it.copy(stageFps = app.civilight.pro.core.model.FrameRates.stage(fps)) }
    fun setTransitionFps(fps: Int) = update { it.copy(transitionFps = app.civilight.pro.core.model.FrameRates.transition(fps)) }
    fun setTiltFollow(on: Boolean) = update { it.copy(tiltFollow = on) }
    fun setAutoScale(on: Boolean) = update { it.copy(autoScale = on) }
    fun setClearGlass(on: Boolean) = update { it.copy(clearGlass = on) }
    fun setHomeLayout(l: app.civilight.pro.core.model.HomeLayout) = update { it.copy(homeLayout = l) }
    fun setHomeView(v: app.civilight.pro.core.model.HomeView) = update { it.copy(homeView = v) }
    /** 홈 정리 모드에서 끌어 바꾼 차례(즐겨찾기 프로젝트 id). */
    fun setHomeOrder(ids: List<String>) = update { it.copy(homeOrder = ids.distinct()) }
    fun setColorPickerMode(m: app.civilight.pro.core.model.ColorPickerMode) = update { it.copy(colorPickerMode = m) }
    fun setHidden(projectId: String, hidden: Boolean) = update { s ->
        val rest = s.hiddenProjects.filter { it != projectId }
        s.copy(
            hiddenProjects = if (hidden) rest + projectId else rest,
            // 가린 프로젝트가 「이어 쓰기」로 드러나지 않게.
            lastProjectId = if (hidden && s.lastProjectId == projectId) null else s.lastProjectId,
        )
    }
}

/**
 * 테마 목록: 앱에 넣은 테마(assets/themes) + 사용자가 불러온 테마(files/themes).
 * 테마는 데이터(JSON)만 받는다 — 실행 코드 없음.
 */
class ThemeRepository internal constructor(private val storage: AppStorage) {
    private val userDir: Vfs = storage.files.sub("themes")
    private val _themes = MutableStateFlow(loadAll())
    val themes: StateFlow<List<ThemeTokens>> = _themes.asStateFlow()

    val default: ThemeTokens get() = _themes.value.firstOrNull { it.isDefault && it.builtin } ?: _themes.value.first()

    fun byId(id: String): ThemeTokens = _themes.value.firstOrNull { it.id == id } ?: default

    private fun loadAll(): List<ThemeTokens> {
        val builtin = storage.bundled("themes", ".theme.json").mapNotNull { text ->
            runCatching { ThemeParser.parse(text, builtin = true) }.getOrNull()
        }
        val user = userDir.list("").filter { it.endsWith(".theme.json") }.mapNotNull { name ->
            runCatching { ThemeParser.parse(userDir.readText(name), builtin = false) }.getOrNull()
        }.filter { u -> builtin.none { it.id == u.id } }
        // 기본 테마를 맨 앞에.
        return builtin.sortedByDescending { it.isDefault } + user.sortedBy { it.nameKo }
    }

    /** 테마 글(JSON)에서 불러오기. 실패하면 이유를 담은 예외. 안드로이드 파일(Uri)은 androidMain의 `import(uri)`. */
    suspend fun importText(text: String): ThemeTokens = withContext(Io) {
        if (text.encodeToByteArray().size > ThemeParser.MAX_BYTES) throw ThemeParser.InvalidTheme("파일이 너무 커요")
        val parsed = ThemeParser.parse(text, builtin = false)
        if (_themes.value.any { it.builtin && it.id == parsed.id }) throw ThemeParser.InvalidTheme("앱에 들어 있는 테마와 id가 같아요")
        userDir.writeAtomic("${parsed.id}.theme.json", text)
        _themes.value = loadAll()
        parsed
    }

    /** 불러온 테마 지우기 (앱에 든 테마는 못 지움). */
    suspend fun remove(id: String) = withContext(Io) {
        val t = _themes.value.firstOrNull { it.id == id } ?: return@withContext
        if (t.builtin) return@withContext
        userDir.delete("$id.theme.json")
        _themes.value = loadAll()
    }
}

/**
 * 앱 파일 층: 앱 안 파일([files]: 안드로이드 `filesDir`, 웹 브라우저 저장소)과 앱에 넣은 데이터 파일([bundled]: 안드로이드 assets).
 * [bundled]는 폴더 이름 · 끝 이름으로 글들을 이름 순으로 돌려준다.
 */
class AppStorage(
    val files: Vfs,
    val bundled: (dir: String, suffix: String) -> List<String>,
)

/** 앱 전체에서 하나. 안드로이드는 `AppContainer(context)`(androidMain), 웹은 브라우저 저장소로 만든다. */
class AppContainer(val storage: AppStorage) {
    val scope = CoroutineScope(SupervisorJob() + MainDispatcher)
    val settings = SettingsRepository(storage, scope)
    val themes = ThemeRepository(storage)
    val projects = ProjectRepository(storage, scope)
}
