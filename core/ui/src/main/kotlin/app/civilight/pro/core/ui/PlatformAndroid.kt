package app.civilight.pro.core.ui

/*
 * 안드로이드에서만 되는 일. 이름과 모양은 웹 갈래(claude/qr-wireless-web)의 `expect`와 같다 —
 * 그래서 이것만 부르는 화면 파일은 웹으로 글자 그대로 옮겨진다. 기능 모듈은 `android.*`를 직접 부르지 않고 여기 것을 쓴다.
 */

import android.content.ClipData
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.window.DialogProperties
import app.civilight.pro.core.data.IoDispatcher
import java.text.Collator
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun BackHandler(enabled: Boolean = true, onBack: () -> Unit) = androidx.activity.compose.BackHandler(enabled, onBack)

/** 사진 고르기(시스템 사진 선택기, 권한 없음). 돌려준 것을 부르면 창이 뜨고, 고른 사진의 바이트가 [onPicked]로 온다(안 고르면 null). */
@Composable
fun rememberPhotoPicker(onPicked: (ByteArray?) -> Unit): () -> Unit {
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

/** 그림 바이트 → 화면 그림. 긴 변이 [maxEdge]를 넘으면 줄이고 EXIF 방향을 반영한다. 못 읽으면 null. 메인 스레드에서 부르지 않는다. */
fun decodePhoto(bytes: ByteArray, maxEdge: Int = 2048): ImageBitmap? =
    runCatching { PhotoDecode.decodeBytes(bytes, maxEdge)?.asImageBitmap() }.getOrNull()

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun imeVisible(): Boolean = WindowInsets.isImeVisible

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun imeTargetBottom(): Int = WindowInsets.imeAnimationTarget.getBottom(LocalDensity.current)

fun plainTextClip(label: String, text: String): ClipEntry = ClipEntry(ClipData.newPlainText(label, text))

fun koreanCollator(): Comparator<String> {
    val c = Collator.getInstance(Locale.KOREAN)
    return Comparator { a, b -> c.compare(a, b) }
}

fun localParts(epochMs: Long): LocalParts {
    val t = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault())
    return LocalParts(t.year, t.monthValue, t.dayOfMonth, t.hour, t.minute, t.dayOfWeek.value)
}

fun fullScreenDialogProperties(): DialogProperties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)

/** 소리 없이 다른 앱으로 넘길 글(웹 버전 주소 보내기 등). */
@Composable
fun rememberTextSender(): (text: String) -> Unit {
    val context = LocalContext.current
    return { text ->
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        runCatching { context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
