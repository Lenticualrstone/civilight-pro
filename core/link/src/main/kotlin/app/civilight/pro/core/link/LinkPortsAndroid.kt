package app.civilight.pro.core.link

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import okhttp3.OkHttpClient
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
