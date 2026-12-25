package app.civilight.pro.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.civilight.pro.core.data.IoDispatcher
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.LocalNotice
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal const val PhotoUnread = "사진을 열지 못함 · 다른 사진 선택"

/**
 * 사진 하나를 골라(또는 이미 있는 그림을 다시) 자르고 저장한다. 페이지의 이미지 블록이 쓴다.
 * - [recropPath]가 없으면 열리자마자 사진 선택기. 고르지 않고 닫으면 [onDismiss].
 * - 있으면 그 그림을 자르기 화면에 바로 띄운다(저장된 그림 안에서만 다시 자를 수 있다).
 * - [open]을 끄면 물러나는 움직임이 보인다(부르는 쪽은 [Lingering]으로 감싼다).
 * - 완료하면 `media/<sha256>.webp`에 저장하고 [onSaved]에 그 경로.
 */
@Composable
fun ImageCropDialog(store: ProjectStore, outW: Int, outH: Int, recropPath: String? = null, maxEdge: Int = 1600, onDismiss: () -> Unit, onSaved: (String) -> Unit, open: Boolean = true) {
    val notice = LocalNotice.current
    val scope = rememberCoroutineScope()
    var asked by rememberSaveable { mutableStateOf(false) }
    var crop by remember { mutableStateOf<CropState?>(null) }

    suspend fun load(read: () -> androidx.compose.ui.graphics.ImageBitmap?) {
        val img = withContext(IoDispatcher) { read() }
        if (img != null) crop = CropState(img, outW, outH) else { notice.show(PhotoUnread); onDismiss() }
    }
    val pick = rememberPhotoPicker { bytes -> if (bytes == null) onDismiss() else scope.launch { load { decodePhoto(bytes) } } }
    LaunchedEffect(recropPath) {
        if (recropPath != null) load { store.loadPhoto(recropPath) } else if (!asked) { asked = true; pick() }
    }

    crop?.let { CropScreen(it, circle = false, title = "이미지 자르기", onCancel = onDismiss, save = { img -> store.savePhoto(img, maxEdge) }, onDone = onSaved, open = open) }
}
