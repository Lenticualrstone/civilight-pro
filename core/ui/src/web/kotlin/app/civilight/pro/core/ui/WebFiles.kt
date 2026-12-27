package app.civilight.pro.core.ui

import kotlinx.browser.document
import org.khronos.webgl.ArrayBuffer
import org.khronos.webgl.Int8Array
import org.khronos.webgl.get
import org.khronos.webgl.set
import org.w3c.dom.HTMLAnchorElement
import org.w3c.dom.HTMLInputElement
import org.w3c.dom.url.URL
import org.w3c.files.Blob
import org.w3c.files.BlobPropertyBag
import org.w3c.files.FileReader
import org.w3c.files.get

/** 브라우저 ArrayBuffer → 바이트. */
fun ArrayBuffer.toByteArray(): ByteArray {
    val a = Int8Array(this)
    return ByteArray(a.length) { a[it] }
}

/** 웹 파일 열기 · 내려받기(브라우저 기본 창). 파일은 서버로 가지 않는다 — 브라우저 안에서만 읽고 만든다. */
object WebFiles {
    /** 파일 하나를 고르게 한다. [accept]는 input accept 값. 고른 파일 이름과 바이트(못 읽으면 바이트만 null), 안 고르면 둘 다 null. */
    fun pick(accept: String, onPicked: (name: String?, bytes: ByteArray?) -> Unit) {
        val input = document.createElement("input") as HTMLInputElement
        input.type = "file"
        input.accept = accept
        input.onchange = {
            val file = input.files?.get(0)
            if (file == null) onPicked(null, null)
            else {
                val reader = FileReader()
                reader.onload = { onPicked(file.name, (reader.result as? ArrayBuffer)?.toByteArray()) }
                reader.onerror = { onPicked(file.name, null) }
                reader.readAsArrayBuffer(file)
            }
        }
        input.click()
    }

    /** 바이트를 [name] 파일로 내려받게 한다. */
    fun download(name: String, bytes: ByteArray, mime: String) {
        val arr = Int8Array(bytes.size)
        for (i in bytes.indices) arr[i] = bytes[i]
        val parts = JsArray<JsAny?>()
        parts[0] = arr
        val url = URL.createObjectURL(Blob(parts, BlobPropertyBag(type = mime)))
        val a = document.createElement("a") as HTMLAnchorElement
        a.href = url
        a.download = name
        document.body?.appendChild(a)
        a.click()
        a.remove()
        URL.revokeObjectURL(url)
    }
}
