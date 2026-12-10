package app.civilight.pro.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.browser.document
import org.jetbrains.skia.Image
import org.khronos.webgl.ArrayBuffer
import org.khronos.webgl.Int8Array
import org.khronos.webgl.get
import org.w3c.dom.HTMLInputElement
import org.w3c.files.FileReader
import org.w3c.files.get

/** 켜진 뒤로 처리기들(나중에 그려진 것이 위). 웹 앱 뿌리가 Esc 키에서 [WebBack.dispatch]를 부른다. */
object WebBack {
    private class Entry(var enabled: Boolean, var onBack: () -> Unit)
    private val stack = ArrayList<Entry>()

    /** 위에서부터 켜진 처리기 하나를 부른다. 불렀으면 true. */
    fun dispatch(): Boolean {
        val e = stack.lastOrNull { it.enabled } ?: return false
        e.onBack()
        return true
    }

    @Composable
    internal fun Register(enabled: Boolean, onBack: () -> Unit) {
        val cb = rememberUpdatedState(onBack)
        val entry = remember { Entry(enabled) { cb.value() } }
        entry.enabled = enabled
        DisposableEffect(entry) {
            stack += entry
            onDispose { stack -= entry }
        }
    }
}

@Composable
actual fun BackHandler(enabled: Boolean, onBack: () -> Unit) = WebBack.Register(enabled, onBack)

@Composable
actual fun rememberPhotoPicker(onPicked: (ByteArray?) -> Unit): () -> Unit {
    val cb = rememberUpdatedState(onPicked)
    return remember { { WebFiles.pick("image/*") { _, bytes -> cb.value(bytes) } } }
}

/** 브라우저 ArrayBuffer → 바이트. */
fun ArrayBuffer.toByteArray(): ByteArray {
    val a = Int8Array(this)
    return ByteArray(a.length) { a[it] }
}

actual fun decodePhoto(bytes: ByteArray, maxEdge: Int): ImageBitmap? = runCatching {
    val img = Image.makeFromEncoded(bytes)
    val long = maxOf(img.width, img.height)
    if (long <= maxEdge) img.toComposeImageBitmap()
    else {
        val k = maxEdge.toFloat() / long
        val w = (img.width * k).toInt().coerceAtLeast(1)
        val h = (img.height * k).toInt().coerceAtLeast(1)
        val surface = org.jetbrains.skia.Surface.makeRasterN32Premul(w, h)
        surface.canvas.drawImageRect(img, org.jetbrains.skia.Rect.makeWH(w.toFloat(), h.toFloat()))
        surface.makeImageSnapshot().toComposeImageBitmap()
    }
}.getOrNull()

@Composable
actual fun imeVisible(): Boolean = WindowInsets.ime.getBottom(LocalDensity.current) > 0

@Composable
actual fun imeTargetBottom(): Int = WindowInsets.ime.getBottom(LocalDensity.current)

@OptIn(ExperimentalComposeUiApi::class)
actual fun plainTextClip(label: String, text: String): ClipEntry = ClipEntry.withPlainText(text)
