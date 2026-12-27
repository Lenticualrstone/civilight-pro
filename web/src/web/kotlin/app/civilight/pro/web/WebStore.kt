package app.civilight.pro.web

import org.khronos.webgl.Int8Array
import org.khronos.webgl.get
import org.khronos.webgl.set
import kotlin.js.Promise
import kotlinx.coroutines.await

/*
 * 브라우저 저장소(IndexedDB) — 이 브라우저에 남기는 파일(지금은 이 창의 설정뿐)을 적는다. 열쇠 = 앱 안 경로, 값 = 바이트.
 * 시작할 때 전부 읽어 메모리에 올리고, 바뀐 파일만 그때그때 적는다(같은 저장소의 쓰기 차례는 IndexedDB가 지켜 줌).
 */

private fun idbOpen(): Promise<JsAny> = js("""new Promise((res, rej) => {
  const r = indexedDB.open('civilight', 1);
  r.onupgradeneeded = () => r.result.createObjectStore('files');
  r.onsuccess = () => res(r.result);
  r.onerror = () => rej(r.error);
})""")

private fun idbLoadAll(db: JsAny): Promise<JsAny> = js("""new Promise((res, rej) => {
  const k = [], v = [];
  const c = db.transaction('files', 'readonly').objectStore('files').openCursor();
  c.onsuccess = () => { const cur = c.result; if (cur) { k.push(String(cur.key)); v.push(new Int8Array(cur.value)); cur.continue(); } else res({ k: k, v: v }); };
  c.onerror = () => rej(c.error);
})""")

private fun keysOf(o: JsAny): JsArray<JsString> = js("o.k")
private fun valuesOf(o: JsAny): JsArray<Int8Array> = js("o.v")
private fun idbPut(db: JsAny, key: String, value: Int8Array) { js("db.transaction('files', 'readwrite').objectStore('files').put(value.buffer, key)") }
private fun idbDelete(db: JsAny, key: String) { js("db.transaction('files', 'readwrite').objectStore('files').delete(key)") }
private fun persistStorage() { js("if (navigator.storage && navigator.storage.persist) navigator.storage.persist()") }

internal class WebStore private constructor(private val db: JsAny) {
    fun put(path: String, bytes: ByteArray?) {
        if (bytes == null) idbDelete(db, path)
        else {
            val a = Int8Array(bytes.size)
            for (i in bytes.indices) a[i] = bytes[i]
            idbPut(db, path, a)
        }
    }

    companion object {
        /** 저장소를 열고 들어 있는 파일을 전부 읽는다. 브라우저가 지우지 않게 「오래 보관」도 요청한다. */
        suspend fun open(): Pair<WebStore, Map<String, ByteArray>> {
            val db = idbOpen().await<JsAny>()
            runCatching { persistStorage() }
            val all = idbLoadAll(db).await<JsAny>()
            val keys = keysOf(all); val values = valuesOf(all)
            val files = LinkedHashMap<String, ByteArray>()
            for (i in 0 until keys.length) {
                val a = values[i]!!
                files[keys[i]!!.toString()] = ByteArray(a.length) { a[it] }
            }
            return WebStore(db) to files
        }
    }
}
