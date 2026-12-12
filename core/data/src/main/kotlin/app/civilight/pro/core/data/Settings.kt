package app.civilight.pro.core.data

import android.content.Context
import android.net.Uri
import app.civilight.pro.core.format.CvltJson
import app.civilight.pro.core.format.ProjectFolder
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
import java.io.File
import java.io.IOException

/** 앱 설정(`files/settings.json`). 처음 화면이 깜빡이지 않게 생성할 때 바로 읽는다. */
class SettingsRepository internal constructor(context: Context, private val scope: CoroutineScope) {
    private val file = File(context.filesDir, "settings.json")
    private val _settings = MutableStateFlow(
        runCatching { CvltJson.decodeFromString(AppSettings.serializer(), file.readText()) }.getOrDefault(AppSettings())
    )
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    fun update(change: (AppSettings) -> AppSettings) {
        _settings.update(change)
        val snapshot = _settings.value
        scope.launch(Io) { runCatching { ProjectFolder.atomicWrite(file, CvltJson.encodeToString(AppSettings.serializer(), snapshot)) } }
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
class ThemeRepository internal constructor(private val context: Context, private val webEdit: WebEditLock = WebEditLock()) {
    private val userDir = File(context.filesDir, "themes").apply { mkdirs() }
    private val _themes = MutableStateFlow(loadAll())
    val themes: StateFlow<List<ThemeTokens>> = _themes.asStateFlow()

    val default: ThemeTokens get() = _themes.value.firstOrNull { it.isDefault && it.builtin } ?: _themes.value.first()

    fun byId(id: String): ThemeTokens = _themes.value.firstOrNull { it.id == id } ?: default

    private fun loadAll(): List<ThemeTokens> {
        val am = context.assets
        val builtin = am.list("themes").orEmpty().filter { it.endsWith(".theme.json") }.sorted().mapNotNull { name ->
            runCatching { ThemeParser.parse(am.open("themes/$name").bufferedReader().readText(), builtin = true) }.getOrNull()
        }
        val user = userDir.listFiles()?.filter { it.name.endsWith(".theme.json") }?.mapNotNull { f ->
            runCatching { ThemeParser.parse(f.readText(), builtin = false) }.getOrNull()
        }.orEmpty().filter { u -> builtin.none { it.id == u.id } }
        // 기본 테마를 맨 앞에.
        return builtin.sortedByDescending { it.isDefault } + user.sortedBy { it.nameKo }
    }

    /** 웹이 고친 테마 파일을 다시 읽는다(QR 무선 연결, [WebEditLock]). */
    internal fun reread() { _themes.value = loadAll() }

    /** 파일에서 테마 불러오기. 실패하면 이유를 담은 예외. 웹에서 고치는 중이면 [WebEditLockedException]. */
    suspend fun import(uri: Uri): ThemeTokens = withContext(Io) {
        if (webEdit.locked) throw WebEditLockedException()
        val text = context.contentResolver.openInputStream(uri)?.use { s ->
            val bytes = s.readNBytes(ThemeParser.MAX_BYTES + 1)
            if (bytes.size > ThemeParser.MAX_BYTES) throw ThemeParser.InvalidTheme("파일이 너무 커요")
            bytes.toString(Charsets.UTF_8)
        } ?: throw IOException("파일을 열 수 없어요")
        val parsed = ThemeParser.parse(text, builtin = false)
        if (_themes.value.any { it.builtin && it.id == parsed.id }) throw ThemeParser.InvalidTheme("앱에 들어 있는 테마와 id가 같아요")
        ProjectFolder.atomicWrite(File(userDir, "${parsed.id}.theme.json"), text)
        _themes.value = loadAll()
        parsed
    }

    /** 불러온 테마 지우기 (앱에 든 테마는 못 지움). */
    suspend fun remove(id: String) = withContext(Io) {
        val t = _themes.value.firstOrNull { it.id == id } ?: return@withContext
        if (t.builtin) return@withContext
        if (webEdit.locked) throw WebEditLockedException()
        File(userDir, "$id.theme.json").delete()
        _themes.value = loadAll()
    }
}

/** 앱 전체에서 하나. Application에서 만든다. */
class AppContainer(context: Context) {
    private val app = context.applicationContext
    val scope = CoroutineScope(SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate)
    val settings = SettingsRepository(app, scope)

    /** QR 무선 연결: 웹에서 고치는 동안 휴대폰은 읽기만([WebEditLock]). */
    val webEdit = WebEditLock()
    val themes = ThemeRepository(app, webEdit)
    val projects = ProjectRepository(app, scope, webEdit)

    init {
        webEdit.onReread = {
            projects.reread()
            scope.launch(Io) { themes.reread() }
        }
    }
}
