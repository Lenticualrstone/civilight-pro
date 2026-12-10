package app.civilight.pro.core.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import android.content.ClipData
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalDensity
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import app.civilight.pro.core.data.IoDispatcher
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
actual fun BackHandler(enabled: Boolean, onBack: () -> Unit) = androidx.activity.compose.BackHandler(enabled, onBack)

@Composable
actual fun rememberPhotoPicker(onPicked: (ByteArray?) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cb = rememberUpdatedState(onPicked)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) { cb.value(null); return@rememberLauncherForActivityResult }
        scope.launch {
            val bytes = withContext(IoDispatcher) {
                runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
            }
            cb.value(bytes)
        }
    }
    return { launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
}

actual fun decodePhoto(bytes: ByteArray, maxEdge: Int): ImageBitmap? =
    runCatching { PhotoDecode.decodeBytes(bytes, maxEdge)?.asImageBitmap() }.getOrNull()

@OptIn(ExperimentalLayoutApi::class)
@Composable
actual fun imeVisible(): Boolean = WindowInsets.isImeVisible

@OptIn(ExperimentalLayoutApi::class)
@Composable
actual fun imeTargetBottom(): Int = WindowInsets.imeAnimationTarget.getBottom(LocalDensity.current)

actual fun plainTextClip(label: String, text: String): ClipEntry = ClipEntry(ClipData.newPlainText(label, text))
