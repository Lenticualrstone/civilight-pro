package app.civilight.pro.core.data; import app.civilight.pro.core.jvm.*

import app.civilight.pro.core.format.ProjectFolder
import app.civilight.pro.core.format.SettingsText
import app.civilight.pro.core.model.AppSettings
import kotlinx.serialization.json.JsonObject
import java.io.File

/**
 * `settings.json`과 그 앞의 성한 것 `settings.json.bak`(둘 다 기기에만).
 * 읽지 못하면 `.bak`으로, 그것도 안 되면 처음 값 + **있는 프로젝트를 모두 숨긴 것**으로 친다 — 무엇이 숨겨져 있었는지 모르면 잠근 쪽.
 * 만들 때 한 번 읽고, [save]는 [Io] 줄에서만 부른다.
 */
internal class SettingsFile(private val dir: File) {
    private val main = File(dir, "settings.json")
    private val bak = File(dir, "settings.json.bak")

    /** 지금 [main]에 든 성한 글(통째로 읽힌 것 · 우리가 쓴 것). 다음에 쓸 때 [bak]으로 남긴다. */
    private var good: String? = null
    private var goodHidden: List<String> = emptyList()
    /** [main]이 읽지 못한 것이라 덮기 전에 원본을 따로 둘지. */
    private var keepBroken = false
    /** 이 앱이 모르는 칸(더 새로운 앱이 적은 것). 쓸 때마다 함께 적는다. */
    private val unknown: JsonObject

    /** 숨긴 프로젝트 목록을 잃어 모두 숨긴 것으로 쳤다. */
    val lost: Boolean

    /** 읽은 설정(한 번 옮김까지 마친 것). */
    val initial: AppSettings

    /** [initial]이 파일과 달라 한 번 써 두어야 하는지(옮김 · `.bak`에서 되살림). 잃은 것은 사용자가 바꿀 때까지 쓰지 않는다. */
    val dirty: Boolean

    init {
        val text = read(main)
        val a = text?.let(SettingsText::read)
        if (!main.exists() && !bak.exists()) {
            // 한 번도 저장한 적이 없는 새 설치. 숨긴 것도 없다.
            initial = AppSettings.fresh()
            unknown = JsonObject(emptyMap())
            lost = false
            dirty = false
        } else if (a != null && a.hiddenKnown) {
            initial = SettingsText.migrate(a.settings)
            unknown = a.unknown
            lost = false
            dirty = !a.whole || initial != a.settings
            if (a.whole) { good = text; goodHidden = a.settings.hiddenProjects } else keepBroken = true
        } else {
            val b = read(bak)?.let(SettingsText::read)
            val base = a ?: b
            unknown = base?.unknown ?: JsonObject(emptyMap())
            lost = b?.hiddenKnown != true
            val hidden = if (lost) allProjects() else b!!.settings.hiddenProjects
            initial = SettingsText.migrate(base?.settings ?: AppSettings()).let { s ->
                val all = (s.hiddenProjects + hidden).distinct()
                s.copy(
                    hiddenProjects = all, lastProjectId = s.lastProjectId?.takeIf { it !in all },
                    // 다른 설정을 바꿔 새로 적은 뒤에도, 모두 숨긴 까닭을 다시 알릴 수 있게 함께 적는다.
                    hiddenLost = if (lost) all.isNotEmpty() else s.hiddenLost || b!!.settings.hiddenLost,
                )
            }
            dirty = !lost
            keepBroken = main.exists()
        }
    }

    private fun read(f: File): String? = if (f.isFile) runCatching { f.readText() }.getOrNull() else null

    private fun allProjects(): List<String> = File(dir, "projects").listFiles().orEmpty().filter { it.isDirectory && !it.name.startsWith(".") }.map { it.name }.sorted()

    /** [Io] 줄에서. 앞의 성한 것을 `.bak`으로 남기고 새 설정을 쓴다. */
    fun save(settings: AppSettings) {
        val text = SettingsText.write(settings, unknown)
        if (text == good) return
        if (keepBroken) {
            runCatching { ProjectFolder.atomicWrite(File(dir, "settings.json.unread"), main.readBytes()) }
            keepBroken = false
        }
        good?.let { ProjectFolder.atomicWrite(bak, it) }
        ProjectFolder.atomicWrite(main, text)
        // 숨김을 바꾼 것은 `.bak`에도 바로 남긴다 — 한 걸음 옛것으로 되돌아가 숨긴 프로젝트가 드러나지 않게.
        if (good == null || goodHidden != settings.hiddenProjects) ProjectFolder.atomicWrite(bak, text)
        good = text
        goodHidden = settings.hiddenProjects
    }
}
