@file:OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)

package app.civilight.pro.web

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.civilight.pro.core.data.AppContainer
import app.civilight.pro.core.data.AppStorage
import app.civilight.pro.core.format.MemoryVfs
import app.civilight.pro.core.ui.WebLinkInfo
import app.civilight.pro.core.ui.WebVaultGate
import kotlinx.browser.window
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.io.encoding.Base64

/*
 * 휴대폰 무선 연결(QR) — 웹 앱 쪽 상태. 연결 층(link.js)이 보내는 사건을 받아
 * 휴대폰 파일로 앱 파일 층(MemoryVfs)을 만들고, 앱이 고친 것은 휴대폰으로 보낸다.
 *
 * - 원본은 휴대폰. 이 브라우저에는 휴대폰 파일을 남기지 않는다(메모리에만, 끊기면 비움).
 * - 「휴대폰에 저장됨」은 휴대폰이 받았다고(ack) 알려 온 뒤에만.
 * - 설정 파일(settings.json)은 이 브라우저 것(테마 · 어둡게 등)만 쓴다. 가린 프로젝트 목록은 저장하지 않는다.
 * - 기밀 서고는 휴대폰에서 「웹에서도 열기」 했을 때만 파일이 온다. 웹에서 5분 손대지 않으면 잠근다.
 */

private fun jsStart(cb: (String) -> Unit): Unit = js("CivLink.webStart(cb)")
private fun jsRenew(): Unit = js("CivLink.webRenew()")
private fun jsPut(p: String, b: String?): Int = js("CivLink.webPut(p, b)")
private fun jsLockVault(): Unit = js("CivLink.webLockVault()")
private fun jsDisconnect(): Unit = js("CivLink.webDisconnect()")
internal fun nowMs(): Double = js("Date.now()")

sealed interface LinkPhase {
    /** QR을 띄우고 기다림. [qr]이 null이면 중계에 붙는 중. */
    data class Waiting(val qr: String?, val expiresAt: Double, val relayFailed: Boolean = false, val declined: Boolean = false, val connectFailed: Boolean = false) : LinkPhase
    data class Connecting(val device: String, val loading: Boolean = false) : LinkPhase
    data class Connected(val device: String) : LinkPhase
    data class Lost(val device: String, val pending: List<String>, val vaultIds: List<String> = emptyList()) : LinkPhase
}

internal class PhoneLinkModel(
    private val store: WebStore,
    savedLocalSettings: ByteArray?,
    private val bundled: (dir: String, suffix: String) -> List<String>,
) : WebLinkInfo {
    var phase by mutableStateOf<LinkPhase>(LinkPhase.Waiting(null, 0.0))
        private set
    /** 바뀌면 앱을 새로 띄운다(휴대폰 서재를 받음 · 기밀 서고 열림/잠김). */
    var generation by mutableStateOf(0)
        private set
    var container: AppContainer? = null
        private set

    private var pending by mutableStateOf(0)
    private var savedOnce by mutableStateOf(false)
    private var refused by mutableStateOf<String?>(null)
    private var route by mutableStateOf<Boolean?>(null)
    private var vaultIds by mutableStateOf<List<String>?>(null)
    /** 기밀 서고 프로젝트 안에 있는지(앱이 알려 줌). 잠길 때 그 안이었으면 [lockedNotice]. */
    private var viewing = false
    private var lastInput = nowMs()
    /** 기밀 서고가 잠겼을 때 그 안에 있었으면 true — 「잠겼어요 — 휴대폰에서 다시 열어 주세요」. */
    var lockedNotice by mutableStateOf(false)

    private val files = LinkedHashMap<String, ByteArray>()
    private var localSettings: ByteArray? = savedLocalSettings

    /** 연결 전 화면에도 테마를 입히기 위한 설정만 든 앱 묶음. */
    val themeContainer: AppContainer = AppContainer(AppStorage(MemoryVfs(listOfNotNull(localSettings?.let { SETTINGS to it }).toMap()), bundled))

    override val device: String get() = (phase as? LinkPhase.Connected)?.device ?: ""
    override val status: String
        get() = when {
            pending > 0 -> "휴대폰에 보내는 중 · $pending"
            refused != null -> "휴대폰이 받지 않은 것 있음(잠긴 파일)"
            savedOnce -> "휴대폰에 저장됨"
            else -> "연결됨 · 휴대폰은 읽기만"
        }
    override val busy: Boolean get() = pending > 0
    override val lan: Boolean? get() = route
    override val vaultOpen: Boolean get() = vaultIds != null
    override val vaultLeftMs: Long get() = if (vaultIds == null) 0L else (VAULT_IDLE_MS - (nowMs() - lastInput)).toLong().coerceAtLeast(0L)

    // 기밀 서고 5분 무사용 잠금: 화면 그리기와 상관없는 보통 타이머로 센다(탭이 뒤에 있어도 잠그고 휴대폰에 알림).
    fun start() {
        for (ev in listOf("pointerdown", "pointermove", "keydown", "wheel")) window.addEventListener(ev, { lastInput = nowMs() }, true)
        window.setInterval({ if (vaultIds != null && vaultLeftMs <= 0L) lockVault(); null }, 1_000)
        jsStart { onEvent(it) }
    }

    fun renew() = jsRenew()

    /** 끊긴 뒤 「다시 연결」: 새 코드로 기다린다. 휴대폰에 닿지 않은 것은 다음 연결에서 먼저 보낸다. */
    fun reconnect() {
        phase = LinkPhase.Waiting(null, 0.0)
        jsStart { onEvent(it) }
    }

    override fun disconnect() {
        if (busy) return
        jsDisconnect()
        clearPhoneData()
        phase = LinkPhase.Waiting(null, 0.0)
        jsStart { onEvent(it) }
    }

    override fun lockVault() {
        if (vaultIds == null) return
        jsLockVault()
        closeVault()
    }

    override fun viewingVault(on: Boolean) { viewing = on }

    private fun onEvent(json: String) {
        val o = Json.parseToJsonElement(json).jsonObject
        fun str(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull
        when (str("e")) {
            "qr" -> phase = LinkPhase.Waiting(str("text"), o["expires"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull() ?: 0.0,
                declined = (phase as? LinkPhase.Waiting)?.declined == true, connectFailed = (phase as? LinkPhase.Waiting)?.connectFailed == true)
            "state" -> when (str("s")) {
                "connecting" -> phase = LinkPhase.Connecting(str("device") ?: "휴대폰")
                "loading" -> phase = LinkPhase.Connecting(str("device") ?: "휴대폰", loading = true)
                "relay-failed" -> phase = LinkPhase.Waiting(null, 0.0, relayFailed = true)
                "declined" -> phase = LinkPhase.Waiting(null, 0.0, declined = true)
                "connect-failed" -> phase = LinkPhase.Waiting(null, 0.0, connectFailed = true)
            }
            "snapshot" -> {
                files.clear()
                o["files"]?.jsonObject?.forEach { (p, v) -> files[p] = Base64.decode(v.jsonPrimitive.content) }
                vaultIds = null; WebVaultGate.open = false
                refused = null; savedOnce = false
                pending = 0
                phase = LinkPhase.Connected(str("device") ?: "휴대폰")
                remount()
            }
            "route" -> route = when (str("kind")) { "lan" -> true; "internet" -> false; else -> null }
            "ack", "nak" -> {
                pending = o["pending"]?.jsonPrimitive?.intOrNull ?: 0
                if (str("e") == "nak") refused = str("path") else if (pending == 0) savedOnce = true
            }
            "vault" -> {
                if (o["open"]?.jsonPrimitive?.booleanOrNull == true) {
                    val ids = o["ids"]?.jsonArray?.map { it.jsonPrimitive.content } ?: emptyList()
                    o["files"]?.jsonObject?.forEach { (p, v) -> files[p] = Base64.decode(v.jsonPrimitive.content) }
                    vaultIds = ids; WebVaultGate.open = true; lockedNotice = false; lastInput = nowMs()
                    remount()
                } else closeVault()
            }
            "lost" -> {
                val left = o["pending"]?.jsonArray?.map { it.jsonPrimitive.content } ?: emptyList()
                val dev = (phase as? LinkPhase.Connected)?.device ?: (phase as? LinkPhase.Connecting)?.device ?: "휴대폰"
                val vault = vaultIds.orEmpty()
                clearPhoneData()
                phase = LinkPhase.Lost(dev, left, vault)
            }
        }
    }

    private fun closeVault() {
        val ids = vaultIds ?: return
        files.keys.removeAll { p -> ids.any { p.startsWith("projects/$it/") } }
        vaultIds = null; WebVaultGate.open = false
        if (viewing) lockedNotice = true
        viewing = false
        if (phase is LinkPhase.Connected) remount()
    }

    private fun clearPhoneData() {
        files.clear(); vaultIds = null; WebVaultGate.open = false; viewing = false; lockedNotice = false
        container = null; pending = 0; route = null
    }

    private fun remount() {
        val initial = LinkedHashMap(files)
        initial[SETTINGS] = settingsFor(vaultIds.orEmpty())
        val vfs = MemoryVfs(initial) { path, bytes -> onLocalChange(path, bytes) }
        container = AppContainer(AppStorage(vfs, bundled))
        generation++
    }

    private fun onLocalChange(path: String, bytes: ByteArray?) {
        if (path == SETTINGS) {
            // 이 브라우저의 설정만. 가린 프로젝트 목록 · 그 프로젝트를 가리키는 값은 남기지 않는다.
            val clean = stripHidden(bytes ?: return)
            localSettings = clean
            store.put(LOCAL_SETTINGS_KEY, clean)
            return
        }
        if (bytes == null) files.remove(path) else files[path] = bytes
        jsPut(path, bytes?.let { Base64.encode(it) })
        pending++
    }

    private fun settingsJson(): JsonObject =
        localSettings?.let { runCatching { Json.parseToJsonElement(it.decodeToString()).jsonObject }.getOrNull() } ?: JsonObject(emptyMap())

    private fun settingsFor(hidden: List<String>): ByteArray {
        val m = settingsJson().toMutableMap()
        m["hiddenProjects"] = JsonArray(hidden.map { JsonPrimitive(it) })
        return JsonObject(m).toString().encodeToByteArray()
    }

    private fun stripHidden(bytes: ByteArray): ByteArray {
        val o = runCatching { Json.parseToJsonElement(bytes.decodeToString()).jsonObject }.getOrNull() ?: return bytes
        val ids = vaultIds.orEmpty()
        val m = o.toMutableMap()
        m.remove("hiddenProjects")
        val last = (m["lastProjectId"] as? JsonPrimitive)?.contentOrNull
        if (last != null && last in ids) m["lastProjectId"] = JsonNull
        // 홈 순서 등 프로젝트 id 목록에서도 가린 것은 뺀다.
        (m["homeOrder"] as? JsonArray)?.let { arr -> m["homeOrder"] = JsonArray(arr.filter { (it as? JsonPrimitive)?.contentOrNull !in ids }) }
        return JsonObject(m).toString().encodeToByteArray()
    }

    companion object {
        const val SETTINGS = "settings.json"
        /** 브라우저 저장소 안 이 웹 창의 설정 자리(브라우저 서재의 settings.json과 따로). */
        const val LOCAL_SETTINGS_KEY = "web-link/settings.json"
        const val VAULT_IDLE_MS = 5 * 60 * 1000.0
    }
}
