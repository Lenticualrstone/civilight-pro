package app.civilight.pro.core.format; import app.civilight.pro.core.jvm.*

import app.civilight.pro.core.model.AppSettings
import app.civilight.pro.core.model.Terminology
import kotlinx.serialization.descriptors.elementNames
import kotlinx.serialization.json.JsonObject

/** `settings.json`의 글을 읽고 쓰는 규칙(순수 함수). 파일과 `.bak`을 고르는 일은 core:data `SettingsRepository`. */
object SettingsText {
    /**
     * - [whole]: 모든 칸을 그대로 읽었다(앞의 성한 것으로 남겨도 된다).
     * - [hiddenKnown]: 숨긴 프로젝트 목록을 온전히 읽었다. false면 무엇이 숨겨져 있었는지 모른다 — 잠근 쪽으로 다룬다.
     * - [unknown]: 이 앱이 모르는 칸. 다시 쓸 때 [write]에 그대로 넘긴다.
     */
    class Read(val settings: AppSettings, val whole: Boolean, val hiddenKnown: Boolean, val unknown: JsonObject = NONE)

    /** 칸 하나가 모르는 값이어도 나머지는 살린다. 통째로 깨졌으면 null. */
    fun read(text: String): Read? {
        val obj = Salvage.obj(text) ?: return null
        val r = Salvage.byField(AppSettings.serializer(), obj) ?: return null
        val known = AppSettings.serializer().descriptor.elementNames.toSet()
        return Read(r.value, r.lost.isEmpty(), "hiddenProjects" !in r.lost, JsonObject(obj.filterKeys { it !in known }))
    }

    fun write(settings: AppSettings, unknown: JsonObject = NONE): String =
        if (unknown.isEmpty()) CvltJson.encodeToString(AppSettings.serializer(), settings)
        else JsonObject(unknown + (CvltJson.encodeToJsonElement(AppSettings.serializer(), settings) as JsonObject)).toString()

    /**
     * 1.0 디자인으로 한 번 옮긴다: 용어는 누구나 아는 말로, 앱 아이콘이 옛 기본이면 새 기본(책)으로.
     * 숨긴 프로젝트 · 테마 · 밝기 · 즐겨찾기 순서 등 나머지는 그대로. 이미 옮긴 것은 건드리지 않는다.
     */
    fun migrate(s: AppSettings): AppSettings {
        if (s.design >= AppSettings.DESIGN) return s
        return s.copy(
            terminology = Terminology.Standard,
            appIcon = if (s.appIcon == OLD_DEFAULT_ICON) AppSettings().appIcon else s.appIcon,
            design = AppSettings.DESIGN,
        )
    }

    private val NONE = JsonObject(emptyMap())

    /** 0.5.0.0까지의 기본 앱 아이콘. */
    private const val OLD_DEFAULT_ICON = "nib-flame-mono"
}
