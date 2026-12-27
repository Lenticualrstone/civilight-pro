package app.civilight.pro.core.data; import app.civilight.pro.core.jvm.*

import app.civilight.pro.core.format.ProjectFolder
import app.civilight.pro.core.model.AppSettings
import app.civilight.pro.core.model.DarkMode
import app.civilight.pro.core.model.ThemeTokens
import app.civilight.pro.core.plugin.ThemeParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** 앱 설정(`files/settings.json`). 처음 화면이 깜빡이지 않게 생성할 때 바로 읽는다. 깨진 파일은 [SettingsFile]이 다룬다. */
class SettingsRepository internal constructor(
    filesDir: File,
    private val scope: CoroutineScope,
    /** 적지 못했을 때 저절로 다시 해 보기까지(ms). */
    private val retryAfter: Long = 10_000,
) {
    private val file = SettingsFile(filesDir)
    private val _settings = MutableStateFlow(file.initial)
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    /**
     * 설정 파일을 잃어 무엇이 숨겨져 있었는지 알 수 없다. 있던 프로젝트를 모두 [AppSettings.hiddenProjects]에 넣어 두었으니
     * 화면은 알리고 기기 잠금을 푼 뒤 하나씩 다시 보이게 한다. 앱을 켤 때 정해지고 켜 있는 동안 바뀌지 않는다.
     * 하나라도 다시 보이게 할 때까지는 다른 설정을 바꾸고 다시 켜도 true다([AppSettings.hiddenLost]).
     */
    val settingsLost: Boolean = file.lost || file.initial.run { hiddenLost && hiddenProjects.isNotEmpty() }

    private val _saveFailed = MutableStateFlow(false)
    /**
     * 바꾼 설정을 파일에 적지 못했다(저장 공간 부족 등). 화면 값은 바뀐 대로지만 앱을 다시 켜면 옛 설정이다 — 방금 숨긴 프로젝트도 다시 보인다.
     * 화면은 알리고 [retrySave]를 부를 수 있게 한다. 저절로도 다시 해 보고, 적히면 풀린다.
     */
    val saveFailed: StateFlow<Boolean> = _saveFailed.asStateFlow()
    private var retry: Job? = null

    init {
        if (file.dirty) retrySave()
    }

    /** 바꾼 차례대로 적는다(여러 스레드에서 불러도 옛 값이 나중에 적히지 않게). */
    fun update(change: (AppSettings) -> AppSettings) = synchronized(this) {
        _settings.update(change)
        val snapshot = _settings.value
        scope.launch(Io) { save(snapshot) }
        Unit
    }

    /** 지금 설정을 다시 적는다. 결과는 [saveFailed]로. */
    fun retrySave() { scope.launch(Io) { save(_settings.value) } }

    /** [Io] 줄에서. */
    private fun save(settings: AppSettings) {
        val ok = runCatching { file.save(settings) }.isSuccess
        _saveFailed.value = !ok
        retry?.cancel()
        retry = if (ok) null else scope.launch { delay(retryAfter); retrySave() }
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
    // ── 새 디자인(0.6) ──
    fun setScriptFont(f: app.civilight.pro.core.model.ScriptFont) = update { it.copy(scriptFont = f) }
    fun setLight(l: app.civilight.pro.core.model.LightColor) = update { it.copy(light = l) }
    fun setWebAddressSeen(seen: Boolean = true) = update { it.copy(webAddressSeen = seen) }
    fun setSideChapters(open: Boolean) = update { it.copy(sideChapters = open) }
    fun setSideWiki(open: Boolean) = update { it.copy(sideWiki = open) }

    fun setColorPickerMode(m: app.civilight.pro.core.model.ColorPickerMode) = update { it.copy(colorPickerMode = m) }
    fun setHidden(projectId: String, hidden: Boolean) = update { s ->
        val rest = s.hiddenProjects.filter { it != projectId }
        s.copy(
            hiddenProjects = if (hidden) rest + projectId else rest,
            hiddenLost = hidden && s.hiddenLost,
            // 가린 프로젝트가 「이어 쓰기」로 드러나지 않게.
            lastProjectId = if (hidden && s.lastProjectId == projectId) null else s.lastProjectId,
        )
    }

    /** 영구 삭제한 프로젝트를 숨긴 목록에서 뺀다. 다시 보이게 한 것이 아니다([settingsLost]). */
    internal fun forget(projectId: String) {
        if (projectId in _settings.value.hiddenProjects) update { it.copy(hiddenProjects = it.hiddenProjects - projectId) }
    }
}

/**
 * 테마 목록: 앱에 넣은 테마(assets/themes) + 사용자가 불러온 테마(files/themes).
 * 테마는 데이터(JSON)만 받는다 — 실행 코드 없음.
 */
class ThemeRepository internal constructor(private val storage: AppStorage, private val webEdit: WebEditLock = WebEditLock()) {
    private val userDir = File(storage.files, "themes").apply { mkdirs() }
    private val _themes = MutableStateFlow(loadAll())
    val themes: StateFlow<List<ThemeTokens>> = _themes.asStateFlow()

    val default: ThemeTokens get() = _themes.value.firstOrNull { it.isDefault && it.builtin } ?: _themes.value.first()

    fun byId(id: String): ThemeTokens = _themes.value.firstOrNull { it.id == id } ?: default

    private fun loadAll(): List<ThemeTokens> {
        val builtin = storage.bundled("themes").mapNotNull { text -> runCatching { ThemeParser.parse(text, builtin = true) }.getOrNull() }
        val user = userDir.listFiles()?.filter { it.name.endsWith(".theme.json") }?.mapNotNull { f ->
            runCatching { ThemeParser.parse(f.readText(), builtin = false) }.getOrNull()
        }.orEmpty().filter { u -> builtin.none { it.id == u.id } }
        // 기본 테마를 맨 앞에, 나머지는 이름 순. 불러온 것은 뒤에.
        return builtin.sortedWith(compareByDescending<ThemeTokens> { it.isDefault }.thenBy { it.nameKo }) + user.sortedBy { it.nameKo }
    }

    /** 웹이 고친 테마 파일을 다시 읽는다(QR 무선 연결, [WebEditLock]). */
    internal fun reread() { _themes.value = loadAll() }

    /** 고른 테마 파일을 읽기만 한다(넣기 전에 흐린 글자를 알리려고). 실패하면 이유를 담은 예외. */
    suspend fun read(uri: DocUri): ThemeFile = withContext(Io) {
        if (webEdit.locked) throw WebEditLockedException()
        val text = storage.input(uri)?.use { s ->
            val bytes = s.readUpTo(ThemeParser.MAX_BYTES + 1)
            if (bytes.size > ThemeParser.MAX_BYTES) throw ThemeParser.InvalidTheme("파일이 너무 큼")
            bytes.toString(Charsets.UTF_8)
        } ?: throw IOException("파일을 열 수 없음")
        val parsed = ThemeParser.parse(text, builtin = false)
        if (_themes.value.any { it.builtin && it.id == parsed.id }) throw ThemeParser.InvalidTheme("앱에 든 테마와 id가 같음")
        ThemeFile(parsed, text)
    }

    /** 읽어 둔 테마를 넣는다. 웹에서 고치는 중이면 [WebEditLockedException]. */
    suspend fun add(file: ThemeFile): ThemeTokens = withContext(Io) {
        if (webEdit.locked) throw WebEditLockedException()
        ProjectFolder.atomicWrite(File(userDir, "${file.tokens.id}.theme.json"), file.text)
        _themes.value = loadAll()
        file.tokens
    }

    /** 파일에서 테마 불러오기: 읽고 바로 넣는다. */
    suspend fun import(uri: DocUri): ThemeTokens = add(read(uri))

    /** 불러온 테마 지우기 (앱에 든 테마는 못 지움). */
    suspend fun remove(id: String) = withContext(Io) {
        val t = _themes.value.firstOrNull { it.id == id } ?: return@withContext
        if (t.builtin) return@withContext
        if (webEdit.locked) throw WebEditLockedException()
        File(userDir, "$id.theme.json").delete()
        _themes.value = loadAll()
    }
}

/** 많아야 [max]바이트까지만 읽는다(`readNBytes(Int)`는 API 33부터라 쓰지 않는다). */
private fun java.io.InputStream.readUpTo(max: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream(); val buf = ByteArray(8192)
    while (out.size() < max) { val n = read(buf, 0, minOf(buf.size, max - out.size())); if (n < 0) break; out.write(buf, 0, n) }
    return out.toByteArray()
}

/** 읽었지만 아직 넣지 않은 테마 파일. */
class ThemeFile internal constructor(val tokens: ThemeTokens, internal val text: String)

/** 기기가 저장소에 주는 것. 안드로이드는 `androidStorage(context)`, 웹은 메모리 디스크. */
class AppStorage(
    /** 앱 내부 폴더(`filesDir`). */
    val files: File,
    /** 0.5까지 가져오기가 쓰던 임시 자리(`cacheDir`). */
    val oldCache: File? = null,
    /** 앱에 넣은 글 파일(`themes` · `templates` 폴더)의 글, 이름 차례로. */
    val bundled: (dir: String) -> List<String> = { emptyList() },
    val input: (DocUri) -> InputStream? = { null },
    val output: (DocUri) -> OutputStream? = { null },
)

/** 앱 전체에서 하나. Application에서 만든다. */
class AppContainer(storage: AppStorage) {
    val scope = CoroutineScope(SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate)
    val settings = SettingsRepository(storage.files, scope)

    /** QR 무선 연결: 웹에서 고치는 동안 휴대폰은 읽기만([WebEditLock]). */
    val webEdit = WebEditLock()
    val themes = ThemeRepository(storage, webEdit)
    val projects = ProjectRepository(
        storage.files, scope, webEdit, storage.oldCache,
        templateTexts = { storage.bundled("templates") }, input = storage.input, output = storage.output, onPurged = settings::forget,
    )

    /** 쓰던 글 · 보던 자리(기기에만). 앱이 뒤로 갈 때 [SessionStore.flush]. */
    val session = SessionStore(storage.files, scope)

    init {
        scope.launch { session.tidy(projects) }
        // 숨긴 프로젝트의 사본(읽히는 부분만 옮긴 것 · 같은 프로젝트를 가져온 것)도 숨긴 채로.
        projects.onRescued = { from, to -> if (from in settings.settings.value.hiddenProjects) settings.setHidden(to, true) }
        projects.onBlockMoved = session::blockMoved
        webEdit.beforeUnlock = projects::rereadThen
        webEdit.onReread = {
            projects.reread()
            scope.launch(Io) { themes.reread() }
        }
    }
}
