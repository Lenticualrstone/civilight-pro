package app.civilight.pro.core.link

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import okhttp3.OkHttpClient
import java.io.File
import java.io.FileNotFoundException
import java.util.concurrent.TimeUnit

/** 휴대폰에서 쓰는 진짜 [LinkPorts]. */
internal class AndroidLinkPorts(private val context: Context) : LinkPorts {
    /** 만드는 데 시간이 걸려(TLS 준비) 처음 이을 때 만든다 — 앱 화면을 그리다 멈추지 않게. */
    private val http = lazy(::linkHttp)

    override fun log(line: String, error: Throwable?) {
        if (error == null) Log.i(TAG, line) else Log.w(TAG, line, error) // 진단: adb logcat -s CivLink
    }

    override fun online(): Boolean = hasInternet(context)

    override fun networks(): List<String> = networkDiag(context)

    override fun loadEngine() { WebRtcEngine.factory(context) }

    override fun peer(events: WebRtcPeer.Events): LinkPeer = WebRtcPeer(context, events)

    override fun warmUp(onDiag: (String) -> Unit): AutoCloseable = WarmUp(context, onDiag)

    override suspend fun room(
        code: LinkCode, scope: CoroutineScope, onDiag: (String) -> Unit, onNote: suspend (JsonObject) -> Unit,
    ): LinkRoom {
        val client = withContext(Dispatchers.IO) { http.value }
        return RelayRoom(code, ME, client, scope, onDiag, onNote)
    }

    /**
     * 웹에 보내는 저장 폴더(`filesDir`) 밖, 백업에서 늘 빠지는 자리. 클라우드에도 새 기기로 옮길 때에도 따라가지 않는다
     * (앱의 백업 규칙 파일에 적지 않아도 된다).
     */
    private val keptFile get() = File(context.noBackupFilesDir, "web-link/kept.json")

    override fun readKept(): String? =
        try { AtomicFile(keptFile).readFully().decodeToString() } catch (e: FileNotFoundException) { null }

    override fun writeKept(text: String?) {
        val f = AtomicFile(keptFile)
        if (text == null) { f.delete(); return }
        keptFile.parentFile?.mkdirs()
        val out = f.startWrite()
        try {
            out.write(text.encodeToByteArray())
            f.finishWrite(out) // 디스크까지 내린 뒤 이름을 바꾼다
        } catch (e: Exception) {
            f.failWrite(out)
            throw e
        }
    }

    override fun release() {
        if (http.isInitialized()) http.value.shutdown()
    }

    private companion object {
        const val ME = "phone"
        const val TAG = "CivLink"
    }
}

/** 중계 소켓용. 닫자는 말에 중계가 답하지 않아도 5초 뒤에는 소켓을 놓는다. */
internal fun linkHttp(): OkHttpClient =
    OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS).webSocketCloseTimeout(5, TimeUnit.SECONDS).build()

internal fun OkHttpClient.shutdown() {
    dispatcher.executorService.shutdown()
    connectionPool.evictAll()
}
