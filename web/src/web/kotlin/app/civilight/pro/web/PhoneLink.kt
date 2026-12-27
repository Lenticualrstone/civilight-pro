@file:OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)

package app.civilight.pro.web

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.civilight.pro.core.data.AppContainer
import app.civilight.pro.core.data.webStorage
import app.civilight.pro.core.format.SettingsText
import app.civilight.pro.core.jvm.MemoryDisk
import app.civilight.pro.core.jvm.readBytes
import app.civilight.pro.core.model.AppSettings
import app.civilight.pro.core.ui.WebVaultGate
import app.civilight.pro.weblink.LinkNotice
import app.civilight.pro.weblink.WebLinkInfo
import kotlinx.browser.window
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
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
import org.w3c.dom.BeforeUnloadEvent
import org.w3c.dom.StorageEvent
import java.io.File
import kotlin.coroutines.resume
import kotlin.io.encoding.Base64

/*
 * 휴대폰 무선 연결(QR) — 웹 앱 쪽 상태. 연결 층(link.js)이 보내는 사건을 받아
 * 휴대폰 파일로 메모리 디스크(MemoryDisk)를 만들고, 앱이 고친 것은 휴대폰으로 보낸다.
 *
 * - 원본은 휴대폰. 이 브라우저에는 휴대폰 파일을 남기지 않는다(메모리에만, 끊기면 비움).
 * - 저절로 끊겼을 때만 둘을 메모리에 쥐고 다시 연결하기를 기다린다: 휴대폰에 닿지 않은 파일([Unsent])과 입력 칸에 쓰던 글([session]).
 *   다시 이으면 휴대폰의 지금 서재를 먼저 받아 견준 뒤에 보낸다 — 끊긴 사이 휴대폰에서 쓴 글을 덮지 않게.
 * - 「휴대폰에 저장됨」은 휴대폰이 받았다고(ack) 알려 온 뒤에만.
 * - 설정 파일(settings.json)은 이 브라우저 것(테마 · 어둡게 등)만 쓴다. 가린 프로젝트 목록은 저장하지 않는다.
 * - 숨긴 프로젝트는 휴대폰에서 웹에도 열었을 때만 파일이 온다. 웹에서 5분 손대지 않으면 잠근다.
 * - 휴대폰에서 「이 컴퓨터 기억」을 켰을 때만 다시 이을 열쇠를 이 브라우저에 적는다([KeptPhones]). 저장소를 쓸 수 없으면 답하지 않는다(QR만).
 */

private fun jsStart(cb: (String) -> Unit): Unit = js("CivLink.webStart(cb)")
private fun jsRenew(): Unit = js("CivLink.webRenew()")
private fun jsPut(p: String, b: String?): Int = js("CivLink.webPut(p, b)")
private fun jsLockVault(): Unit = js("CivLink.webLockVault()")
private fun jsDisconnect(): Unit = js("CivLink.webDisconnect()")
private fun jsRooms(json: String): Unit = js("CivLink.webRooms(json)")
private fun jsListenAgain(): Unit = js("CivLink.webListenAgain()")
private fun jsKept(me: String, r: String): Unit = js("CivLink.webKept(me, r)")
private fun jsForget(): Unit = js("CivLink.webForget()")
private fun jsNewName(): String = js("CivLink.newName()")
internal fun nowMs(): Double = js("Date.now()")

// 기억한 휴대폰의 자리. IndexedDB(WebStore)는 적혔는지 나중에야 알 수 있어, 바로 적히는 저장소에 두고 적힌 것을 되읽어 본다.
private fun jsReadKept(): String? = js("(() => { try { return localStorage.getItem('civilight-kept'); } catch (e) { return null; } })()")
private fun jsWriteKept(text: String?): Boolean = js("""(() => {
    try {
        if (text === null) localStorage.removeItem('civilight-kept'); else localStorage.setItem('civilight-kept', text);
        return localStorage.getItem('civilight-kept') === text;
    } catch (e) { return false; }
})()""")

sealed interface LinkPhase {
    /** QR을 띄우고 기다림. [qr]이 null이면 중계에 붙는 중. */
    data class Waiting(val qr: String?, val expiresAt: Double, val relayFailed: Boolean = false, val declined: Boolean = false, val connectFailed: Boolean = false) : LinkPhase
    data class Connecting(val device: String, val loading: Boolean = false) : LinkPhase
    data class Connected(val device: String) : LinkPhase
    /** [pending] = 휴대폰에 닿지 않은 파일의 수, [drafting] = 원고에 넣지 않은 글이 입력 칸에 남아 있었는지. */
    data class Lost(val device: String, val pending: Int, val drafting: Boolean) : LinkPhase
}

internal class PhoneLinkModel(
    private val store: WebStore,
    savedLocalSettings: ByteArray?,
) : WebLinkInfo {
    var phase by mutableStateOf<LinkPhase>(LinkPhase.Waiting(null, 0.0))
        private set
    /** 바뀌면 앱을 새로 띄운다(휴대폰 서재를 받음 · 숨긴 프로젝트 열림/잠김). */
    var generation by mutableStateOf(0)
        private set
    var container: AppContainer? = null
        private set

    private var pending by mutableStateOf(0)
    private var savedOnce by mutableStateOf(false)
    /** 휴대폰에 닿지 않아 쥐고 있는 파일의 수. */
    private var held by mutableStateOf(0)
    /** 휴대폰이 적지 못한 것(저장 공간 등). 잠시 뒤 다시 보낸다. */
    private val failed = HashSet<String>()
    private var retryAt = 0.0
    /** 휴대폰이 받을 수 없다고 한 파일이 있었는지(규칙에 어긋난 것). 다시 보내지 않는다. */
    private var rejected by mutableStateOf(false)
    private val unsent = Unsent()
    private var route by mutableStateOf<Boolean?>(null)
    private var vaultIds by mutableStateOf<List<String>?>(null)
    /** 숨긴 프로젝트 프로젝트 안에 있는지(앱이 알려 줌). 잠길 때 그 안이었으면 [lockedNotice]. */
    private var viewing = false
    private var lastInput = nowMs()
    override var lockedNotice by mutableStateOf(false)
        private set
    override fun lockedSeen() { lockedNotice = false }
    override var notice by mutableStateOf<LinkNotice?>(null)
        private set
    override fun noticeSeen() { notice = null }

    private val files = LinkedHashMap<String, ByteArray>()

    /** 앱 묶음과 그 디스크. 앞의 것은 다음에 새로 띄울 때까지 남겨, 막 쓰던 글이 늦게 저장돼도 휴대폰으로 간다. */
    private class Mount(val disk: MemoryDisk, val app: AppContainer) {
        fun drop() { app.scope.cancel(); disk.eject() }
        fun session(): ByteArray? = File(disk.root, SESSION).takeIf { it.isFile }?.readBytes()
    }
    private var mount: Mount? = null
    private var before: Mount? = null
    /** 끊기기 직전의 `session.json`(입력 칸에 쓰던 글 · 보던 자리). 휴대폰으로는 가지 않는 파일이라, 이 창이 쥐었다가 다시 이으면 돌려준다. */
    private var session: ByteArray? = null
    private val drafts = Drafts()

    private val scope = MainScope()
    /** 앱을 새로 띄우거나 비우는 일은 하나씩. 그때마다 쓰던 글부터 적는다. */
    private val turn = Mutex()
    /** 끊긴 뒤 막 고친 글을 거두는 중. */
    private var ending = false
    private var locking = false
    override var settle: (suspend () -> Unit)? = null
    override val drafting: Boolean get() = drafts.any(mount?.session() ?: session)
    override val unreached: Int get() = pending + held
    /** 이 연결에서 다시 잠근 숨긴 프로젝트. 늦게 저장된 것이 이 창에 되살아나지 않게 한다. */
    private val locked = HashSet<String>()
    private var localSettings: ByteArray? = savedLocalSettings

    /** 기억한 휴대폰. 다른 창에서도 바뀌므로 쓰기 전에 [reread]. */
    private var ledger by mutableStateOf(KeptPhones())
    val keptPhones: List<KeptPhones.Phone> get() = ledger.phones
    /** 지금(끊긴 뒤에는 방금까지) 이어진 휴대폰이 기억한 것이면 그 이름. */
    private var keptId by mutableStateOf<String?>(null)
    override val kept: Boolean get() = keptId != null

    /** 연결 전 화면에도 테마를 입히기 위한 설정만 든 앱 묶음. 연결된 동안 설정을 바꿨으면 끊길 때 새로 만든다. */
    var themeContainer: AppContainer by mutableStateOf(themeOnly())
        private set
    private var themedWith: ByteArray? = localSettings

    private fun themeOnly() = AppContainer(webStorage(MemoryDisk("theme", listOfNotNull(localSettings?.let { SETTINGS to it }).toMap()).root))

    override val device: String get() = (phase as? LinkPhase.Connected)?.device ?: ""
    override val status: String
        get() = when {
            pending > 0 -> "휴대폰에 보내는 중 · $pending"
            failed.isNotEmpty() -> "휴대폰이 저장하지 못한 파일 ${held}개 · 휴대폰의 저장 공간 확인"
            held > 0 -> "보내지 못한 파일 ${held}개 · 숨긴 프로젝트를 웹에 열면 보냄"
            rejected -> "휴대폰이 받지 않은 파일 있음"
            savedOnce -> "휴대폰에 저장됨"
            else -> "연결됨 · 휴대폰은 읽기만"
        }
    override val busy: Boolean get() = pending > 0
    override val stuck: Boolean get() = held > 0
    override val lan: Boolean? get() = route
    override val vaultOpen: Boolean get() = vaultIds != null
    override val vaultLeftMs: Long get() = if (vaultIds == null) 0L else (VAULT_IDLE_MS - (nowMs() - lastInput)).toLong().coerceAtLeast(0L)

    // 숨긴 프로젝트 5분 무사용 잠금: 화면 그리기와 상관없는 보통 타이머로 센다(탭이 뒤에 있어도 잠그고 휴대폰에 알림).
    fun start() {
        for (ev in listOf("pointerdown", "pointermove", "keydown", "wheel")) window.addEventListener(ev, { lastInput = nowMs() }, true)
        window.setInterval({ if (vaultIds != null && vaultLeftMs <= 0L) lockVault(); retry(); null }, 1_000)
        // 휴대폰에 없는 글이 이 창에만 있으면, 창을 닫기 전에 브라우저가 한 번 묻는다.
        window.addEventListener("storage", { e -> if ((e as StorageEvent).key.let { it == null || it == KEPT_KEY }) keptElsewhere() })
        window.addEventListener("beforeunload", { e -> if (unreached > 0 || drafting) { e.preventDefault(); (e as BeforeUnloadEvent).returnValue = " " } })
        jsStart { onEvent(it) }
    }

    fun renew() = jsRenew()

    /** 끊긴 뒤 「다시 연결」: 새 코드로 기다린다. 휴대폰에 닿지 않은 것은 서재를 받은 뒤 보낸다. */
    fun reconnect() {
        phase = LinkPhase.Waiting(null, 0.0)
        jsStart { onEvent(it) }
    }

    /** 휴대폰이 먼저 끊은 뒤에는 아무 일도 하지 않는다 — 끊긴 화면이 닿지 않은 글을 말한다. 쥐고 있던 것은 함께 버린다(부르는 쪽이 먼저 묻는다). */
    override fun disconnect() {
        if (busy || ending || phase !is LinkPhase.Connected) return
        jsDisconnect()
        clearPhoneData()
        unsent.forget(); drafts.forget(); held = 0
        keptId = null
        phase = LinkPhase.Waiting(null, 0.0)
        jsStart { onEvent(it) }
    }

    /** 숨긴 프로젝트에 쓰던 글을 먼저 보내고, 휴대폰이 받은 뒤에 잠근다. 잠근 뒤에 닿으면 휴대폰이 받지 않는다. */
    override fun lockVault() {
        if (vaultIds == null || locking) return
        locking = true
        settled {
            withTimeoutOrNull(SETTLE_MS) { while (busy && !ending) delay(50) }
            locking = false
            if (vaultIds != null) { jsLockVault(); closeVault() }
        }
    }

    /** 쓰던 글이 파일로 적힌 뒤에 [then]. 앱을 새로 띄우기 전에 부르지 않으면, 늦게 적힌 글을 새로 띄운 앱이 모르고 덮는다. */
    private fun settled(then: suspend () -> Unit) {
        scope.launch {
            turn.withLock {
                // 막 친 글자는 다음 그림에서야 입력 칸에 들어간다. 뒤에 있는 탭은 그림이 오지 않으므로 끝을 둔다.
                withTimeoutOrNull(FRAMES_MS) { repeat(2) { suspendCancellableCoroutine { c -> window.requestAnimationFrame { if (c.isActive) c.resume(Unit) } } } }
                withTimeoutOrNull(SETTLE_MS) { runCatching { settle?.invoke() } }
                then()
            }
        }
    }

    override fun viewingVault(on: Boolean) { viewing = on }

    // ── 이 컴퓨터 기억 ──

    private fun reread() {
        val read = KeptPhones.read(jsReadKept())
        ledger = read.fresh(nowMs().toLong())
        if (ledger != read) jsWriteKept(ledger.write())
    }

    private fun store(next: KeptPhones): Boolean = jsWriteKept(next.write()).also { if (it) ledger = next }

    private fun openRooms() = jsRooms(JsonArray(ledger.rooms.map { JsonObject(mapOf("r" to JsonPrimitive(it.room), "k" to JsonPrimitive(it.secret))) }).toString())

    /** 다른 창에서 장부가 바뀌었다. 지운 방에서는 곧바로 받지 않고, 새 방이 생겼으면 함께 기다린다. */
    private fun keptElsewhere() {
        val before = ledger.rooms.toSet()
        reread()
        if (keptId != null && ledger.phones.none { it.id == keptId }) { jsForget(); keptId = null }
        openRooms()
        if (!before.containsAll(ledger.rooms)) listenAgain()
    }

    /** 기다리는 중이면 방을 새로 연다. 잇는 중 · 이어진 때에는 건드리지 않는다. */
    private fun listenAgain() { if (phase is LinkPhase.Lost || (phase as? LinkPhase.Waiting)?.qr != null) jsListenAgain() }

    /** 기억한 휴대폰을 지운다. 지금 이어진 휴대폰이면 그쪽에도 지우라고 한다(연결은 그대로). */
    fun forget(id: String) {
        reread()
        if (!store(ledger.forget(id))) return
        if (keptId == id) { jsForget(); keptId = null }
        openRooms()
    }

    override fun forget() { keptId?.let(::forget) }

    private fun onEvent(json: String) {
        val o = Json.parseToJsonElement(json).jsonObject
        fun str(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull
        when (str("e")) {
            // 끊긴 화면을 보이는 동안에도 기억한 휴대폰은 뒤에서 기다린다. 들어올 때까지 화면은 그대로.
            "qr" -> if (phase !is LinkPhase.Lost) phase = LinkPhase.Waiting(str("text"), o["expires"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull() ?: 0.0,
                declined = (phase as? LinkPhase.Waiting)?.declined == true, connectFailed = (phase as? LinkPhase.Waiting)?.connectFailed == true)
            "state" -> when (str("s")) {
                "connecting" -> { keptId = null; phase = LinkPhase.Connecting(str("device") ?: "휴대폰") }
                "loading" -> phase = LinkPhase.Connecting(str("device") ?: "휴대폰", loading = true)
                "relay-failed" -> if (phase !is LinkPhase.Lost) phase = LinkPhase.Waiting(null, 0.0, relayFailed = true)
                "declined" -> phase = LinkPhase.Waiting(null, 0.0, declined = true)
                "connect-failed" -> phase = LinkPhase.Waiting(null, 0.0, connectFailed = true)
            }
            "rooms" -> { reread(); openRooms() }
            "alone" -> listenAgain()
            "entered" -> {
                reread()
                val room = str("r").orEmpty()
                keptId = ledger.of(room)?.id
                store(ledger.entered(room, nowMs().toLong()))
            }
            "keep" -> {
                val key = KeptPhones.key(str("r"), str("k"))
                val id = str("id")
                if (key != null && id != null && KeptPhones.isId(id)) {
                    reread()
                    // 적힌 뒤에만 답한다. 답하지 않으면 휴대폰은 앞의 열쇠를 그대로 쥔다.
                    if (store(ledger.keep(id, str("device") ?: "휴대폰", key, nowMs().toLong(), jsNewName()))) { keptId = id; jsKept(ledger.me!!, key.room) }
                }
            }
            "forget" -> { reread(); keptId?.let { store(ledger.forget(it)) }; keptId = null }
            "snapshot" -> {
                files.clear(); locked.clear()
                vaultIds = null; WebVaultGate.open = false
                savedOnce = false; rejected = false
                pending = 0
                phase = LinkPhase.Connected(str("device") ?: "휴대폰")
                meet(filesIn(o), whole = true)
                if (held > 0 && notice == null) notice = LinkNotice.Held(held)
            }
            "route" -> route = when (str("kind")) { "lan" -> true; "internet" -> false; else -> null }
            "ack", "nak" -> {
                pending = o["pending"]?.jsonPrimitive?.intOrNull ?: 0
                val seq = o["seq"]?.jsonPrimitive?.intOrNull ?: 0
                val path = str("path").orEmpty()
                if (str("e") == "ack") { unsent.arrived(seq); if (path !in unsent.paths) failed -= path }
                else when (str("why")) {
                    "locked" -> unsent.refused(seq)
                    "write" -> { unsent.refused(seq); failed += path; retryAt = nowMs() + RETRY_MS }
                    else -> { unsent.rejected(seq); rejected = true }
                }
                held = unsent.size
                if (pending == 0 && held == 0) savedOnce = true
            }
            "vault" -> {
                if (o["open"]?.jsonPrimitive?.booleanOrNull == true) {
                    val ids = o["ids"]?.jsonArray?.map { it.jsonPrimitive.content } ?: emptyList()
                    val more = filesIn(o)
                    settled {
                        if (ending || phase !is LinkPhase.Connected) return@settled
                        locked -= ids.toSet()
                        vaultIds = ids; WebVaultGate.open = true; lockedNotice = false; lastInput = nowMs()
                        meet(more, whole = false)
                    }
                } else settled { closeVault() }
            }
            "lost" -> lost((phase as? LinkPhase.Connected)?.device ?: (phase as? LinkPhase.Connecting)?.device ?: "휴대폰")
        }
    }

    private fun filesIn(o: JsonObject): Map<String, ByteArray> =
        o["files"]?.jsonObject.orEmpty().mapValues { (_, v) -> Base64.decode(v.jsonPrimitive.content) }

    /** 휴대폰의 지금 파일을 받아 앱을 띄운다. 쥐고 있던 것은 견주어 합친 모양으로 띄우고, 그대로 휴대폰에 보낸다. */
    private fun meet(now: Map<String, ByteArray>, whole: Boolean) {
        val m = unsent.meet(now, whole)
        files.putAll(now)
        m.send.forEach { (p, b) -> if (b == null) files.remove(p) else files[p] = b }
        failed.clear()
        remount()
        m.send.forEach { (p, b) -> send(p, b) }
        held = unsent.size
        if (m.copies.isNotEmpty()) notice = LinkNotice.Copied(m.copies)
    }

    /** 저절로 끊겼다. 막 고친 글까지 파일로 적히게 한 다음에 센다 — 먼저 비우면 그 글은 말없이 사라지고 화면은 다 저장됐다고 말하게 된다. */
    private fun lost(device: String) {
        if (ending) return
        ending = true
        settled {
            unsent.lost()
            val last = mount?.session() ?: session
            clearPhoneData()
            session = last
            held = unsent.size
            ending = false
            phase = LinkPhase.Lost(device, held, drafting)
            reread()
            if (kept && ledger.rooms.isNotEmpty()) jsStart { onEvent(it) }
        }
    }

    /** 휴대폰이 적지 못한 것을 다시 보낸다. */
    private fun retry() {
        if (failed.isEmpty() || busy || ending || phase !is LinkPhase.Connected || nowMs() < retryAt) return
        val again = unsent.again(failed)
        failed.clear()
        again.forEach { (p, b) -> send(p, b) }
        held = unsent.size
    }

    private fun send(path: String, bytes: ByteArray?) {
        pending++
        unsent.sent(jsPut(path, bytes?.let { Base64.encode(it) }), path, bytes)
    }

    private fun closeVault() {
        val ids = vaultIds ?: return
        locked += ids
        unsent.close(ids)
        files.keys.removeAll { p -> ids.any { p.startsWith("projects/$it/") } }
        vaultIds = null; WebVaultGate.open = false
        if (viewing) lockedNotice = true
        viewing = false
        if (phase is LinkPhase.Connected) remount()
    }

    private fun clearPhoneData() {
        files.clear(); locked.clear(); vaultIds = null; WebVaultGate.open = false; viewing = false; lockedNotice = false
        mount?.drop(); before?.drop(); mount = null; before = null
        container = null; pending = 0; route = null; session = null; failed.clear(); notice = null
        if (themedWith !== localSettings) { themeContainer.scope.cancel(); themeContainer = themeOnly(); themedWith = localSettings }
    }

    private fun remount() {
        val initial = LinkedHashMap(files)
        initial[SETTINGS] = settingsFor(vaultIds.orEmpty())
        drafts.carry(mount?.session() ?: session, files.keys)?.let { initial[SESSION] = it }
        session = null
        val disk = MemoryDisk("phone", initial) { path, bytes -> onLocalChange(path, bytes) }
        before?.drop()
        before = mount
        mount = Mount(disk, AppContainer(webStorage(disk.root)))
        container = mount?.app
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
        // 휴대폰이 받는 폴더만. 이 창에서만 쓰는 것(settings.json.bak · 가져오기 임시 자리)은 보내지 않는다.
        if (path.substringBefore('/', "") !in ROOTS) return
        if (locked.none { path.startsWith("projects/$it/") }) { if (bytes == null) files.remove(path) else files[path] = bytes }
        send(path, bytes)
        held = unsent.size
    }

    private fun settingsJson(): JsonObject =
        // 저장해 둔 것이 없으면 새 설치의 처음 값(칸이 비면 옛 설정으로 보고 한 번 옮기려 든다).
        (localSettings?.decodeToString() ?: SettingsText.write(AppSettings.fresh())).let { runCatching { Json.parseToJsonElement(it).jsonObject }.getOrNull() } ?: JsonObject(emptyMap())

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
        const val SESSION = "session.json"
        /** 휴대폰이 웹에서 받는 폴더(앱 `FolderLinkFiles.ROOTS`와 같음). */
        val ROOTS = listOf("projects", "notes", "themes")
        /** 브라우저 저장소 안 이 웹 창의 설정 자리(브라우저 서재의 settings.json과 따로). */
        const val LOCAL_SETTINGS_KEY = "web-link/settings.json"
        const val VAULT_IDLE_MS = 5 * 60 * 1000.0
        /** 막 고친 글이 적히기를 기다리는 끝. 보통은 한두 프레임이다. */
        const val SETTLE_MS = 5_000L
        const val FRAMES_MS = 300L
        const val RETRY_MS = 5_000.0
        private const val KEPT_KEY = "civilight-kept"
    }
}
