package app.civilight.pro.core.plugin; import app.civilight.pro.core.jvm.*

import app.civilight.pro.core.model.ColorRoles
import app.civilight.pro.core.model.ShapeTokens
import app.civilight.pro.core.model.ThemeTokens
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

/**
 * 테마 병합본(`tools/theme/build.py`가 만든 `*.theme.json`, 형식 `civilight-theme/2`)을 읽는다.
 * 실행 코드는 받지 않는다 — 데이터만. 라이트 · 다크 둘 다 있어야 한다.
 */
object ThemeParser {
    const val MAX_BYTES = 512 * 1024

    class InvalidTheme(message: String) : Exception(message)

    private val json = Json { ignoreUnknownKeys = true }

    private val requiredRoles = listOf(
        "primary", "onPrimary", "background", "onBackground", "surface", "onSurface",
        "onSurfaceVariant", "outline", "outlineVariant", "inverseSurface", "inverseOnSurface",
    )

    fun parse(text: String, builtin: Boolean = true): ThemeTokens {
        if (text.length > MAX_BYTES) throw InvalidTheme("파일이 너무 큼")
        val root = runCatching { json.parseToJsonElement(text).jsonObject }.getOrElse { throw InvalidTheme("테마 파일이 아님") }
        val plugin = root.obj("plugin") ?: throw InvalidTheme("테마 파일이 아님")
        if (plugin.str("type") != "theme") throw InvalidTheme("테마 파일이 아님")
        val pluginId = plugin.str("id") ?: throw InvalidTheme("빠진 값이 있음(id)")
        val id = pluginId.substringAfterLast('.').lowercase().filter { it.isLetterOrDigit() || it == '-' }
        if (id.isEmpty()) throw InvalidTheme("빠진 값이 있음(id)")
        val name = plugin["name"]
        val nameKo = (name as? JsonObject)?.str("ko") ?: (name as? JsonPrimitive)?.contentOrNull ?: id
        val nameEn = (name as? JsonObject)?.str("en") ?: nameKo
        val schemes = root.obj("schemes") ?: throw InvalidTheme("빠진 값이 있음(색)")
        val light = schemes.obj("light") ?: throw InvalidTheme("빠진 값이 있음(밝은 색)")
        val dark = schemes.obj("dark") ?: throw InvalidTheme("빠진 값이 있음(어두운 색)")
        val shape = root.obj("shape")
        val surface = root.obj("surfaceMap")
        return ThemeTokens(
            id = id,
            nameKo = nameKo,
            nameEn = nameEn,
            description = plugin.str("description") ?: "",
            isDefault = (plugin["default"] as? JsonPrimitive)?.booleanOrNull ?: false,
            light = roles(light, "밝은 색"),
            dark = roles(dark, "어두운 색"),
            shape = ShapeTokens(
                small = shape.dp("cornerSmall", 8f),
                medium = shape.dp("cornerMedium", 16f),
                large = shape.dp("cornerLarge", 24f),
                blockScene = shape.dp("blockScene", 0f),
                blockNote = shape.dp("blockNote", 14f),
            ),
            surfaceLight = surface?.obj("light")?.values().orEmpty(),
            surfaceDark = surface?.obj("dark")?.values().orEmpty(),
            builtin = builtin,
        )
    }

    private fun roles(o: JsonObject, label: String): ColorRoles {
        for (r in requiredRoles) if (o.color(r) == null) throw InvalidTheme("빠진 값이 있음($label $r)")
        fun c(name: String, fallback: String? = null): Long =
            o.color(name) ?: fallback?.let { o.color(it) } ?: throw InvalidTheme("빠진 값이 있음($label $name)")
        return ColorRoles(
            primary = c("primary"),
            onPrimary = c("onPrimary"),
            primaryContainer = c("primaryContainer", "surface"),
            onPrimaryContainer = c("onPrimaryContainer", "onSurface"),
            secondary = c("secondary", "onSurface"),
            onSecondary = c("onSecondary", "surface"),
            tertiary = c("tertiary", "primary"),
            onTertiary = c("onTertiary", "onPrimary"),
            background = c("background"),
            onBackground = c("onBackground"),
            surface = c("surface"),
            surfaceContainer = c("surfaceContainer", "surface"),
            onSurface = c("onSurface"),
            onSurfaceVariant = c("onSurfaceVariant"),
            outline = c("outline"),
            outlineVariant = c("outlineVariant"),
            inverseSurface = c("inverseSurface"),
            inverseOnSurface = c("inverseOnSurface"),
            inversePrimary = c("inversePrimary", "primary"),
            accent = c("accent", "primary"),
            onAccent = c("onAccent", "onPrimary"),
        ).let { r ->
            fun opt(name: String, fallback: Long): Long = o.color(name) ?: fallback
            r.copy(
                accentContainer = opt("accentContainer", r.primaryContainer),
                link = opt("link", r.accent),
                linkContainer = opt("linkContainer", r.surfaceContainer),
                subtle = opt("subtle", r.onSurfaceVariant),
                subtleContainer = opt("subtleContainer", r.surfaceContainer),
                meta = opt("meta", r.onSurfaceVariant),
                glow = opt("glow", r.accent),
                markLine = opt("markLine", r.tertiary),
                markContainer = opt("markContainer", r.surfaceContainer),
                accentOnBand = opt("accentOnBand", r.inversePrimary),
                linkOnBand = opt("linkOnBand", r.inversePrimary),
                markOnBand = opt("markOnBand", r.inverseOnSurface),
                subtleOnBand = opt("subtleOnBand", r.inverseOnSurface),
                bandSelection = opt("bandSelection", r.inverseSurface),
            )
        }
    }

    /** "#RRGGBB" 또는 "#AARRGGBB" → ARGB. */
    fun hex(s: String): Long? {
        val h = s.trim().removePrefix("#")
        return when (h.length) {
            6 -> h.toLongOrNull(16)?.let { 0xFF000000L or it }
            8 -> h.toLongOrNull(16)
            else -> null
        }
    }

    private fun JsonObject.obj(k: String) = this[k] as? JsonObject
    private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.value(k: String): String? = when (val e: JsonElement? = this[k]) {
        is JsonObject -> (e["\$value"] as? JsonPrimitive)?.contentOrNull
        is JsonPrimitive -> e.contentOrNull
        else -> null
    }
    private fun JsonObject.color(k: String) = value(k)?.let { hex(it) }
    private fun JsonObject?.dp(k: String, def: Float): Float =
        this?.value(k)?.removeSuffix("dp")?.trim()?.toFloatOrNull()?.coerceIn(0f, 999f) ?: def
    private fun JsonObject.values(): Map<String, String> =
        keys.filter { !it.startsWith("$") }.mapNotNull { k -> value(k)?.let { k to it } }.toMap()
}
