package app.civilight.pro.core.ui; import app.civilight.pro.core.jvm.*

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.IoDispatcher
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvBack
import app.civilight.pro.core.designsystem.CvPortal
import app.civilight.pro.core.designsystem.LocalNotice
import app.civilight.pro.core.designsystem.Spinner
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal const val PhotoUnread = "사진을 열지 못함 · 다른 사진 선택"

/** 저장하지 못했을 때. */
private const val PhotoUnsaved = "저장 안 됨 · 저장 공간을 비운 뒤 다시 시도"

/**
 * 페이지의 이미지 블록에 넣을 사진.
 * - [recropPath]가 없으면 열리자마자 사진 선택기. 고른 사진은 원본의 비율 그대로 바로 저장한다. 고르지 않고 닫으면 [onDismiss].
 * - 있으면 그 그림을 자르기 화면에 띄운다. 비율은 정해져 있지 않다(저장된 그림 안에서만 자를 수 있다).
 * - [open]을 끄면 옅어져 사라지는 동안을 그린다(부르는 쪽은 [Lingering]으로 감싼다).
 * - `media/<sha256>.webp`에 저장하고 [onSaved]에 그 경로. 긴 변은 [maxEdge]까지 — 여는 쪽이 읽는 크기와 같다.
 */
@Composable
fun ImageCropDialog(store: ProjectStore, recropPath: String? = null, maxEdge: Int = 2048, onDismiss: () -> Unit, onSaved: (String) -> Unit, open: Boolean = true) {
    val notice = LocalNotice.current
    val scope = rememberCoroutineScope()
    var asked by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var crop by remember { mutableStateOf<FreeCrop?>(null) }

    val pick = rememberPhotoPicker({ saving = true }) { bytes ->
        if (bytes == null) { if (saving) notice.show(PhotoUnread); saving = false; onDismiss() } else scope.launch {
            val img = withContext(IoDispatcher) { decodePhoto(bytes, maxEdge) }
            val path = img?.let { store.keep(it, maxEdge) }
            saving = false
            if (path != null) onSaved(path) else { notice.show(if (img == null) PhotoUnread else PhotoUnsaved); onDismiss() }
        }
    }
    LaunchedEffect(recropPath) {
        if (recropPath == null) { if (!asked) { asked = true; pick() }; return@LaunchedEffect }
        val img = withContext(IoDispatcher) { store.loadPhoto(recropPath) }
        if (img != null) crop = FreeCrop(img) else { notice.show(PhotoUnread); onDismiss() }
    }

    crop?.let { FreeCropScreen(it, "이미지 자르기", onDismiss, { img -> store.keep(img, maxEdge) }, onSaved, open) }
    Saving(saving, onDismiss)
}

/** 저장하고, 페이지로 돌아가자마자 보이게 담아 둔다. */
private suspend fun ProjectStore.keep(image: ImageBitmap, maxEdge: Int): String? = savePhoto(image, maxEdge)?.also { keepPhoto(this, it, image) }

/** 고른 사진을 읽고 저장하는 동안. 화면을 떠나 사진을 잃지 않게 잡아 두고, 오래 걸릴 때만 표시한다(그때는 「뒤로」로 그만둘 수 있다). */
@Composable
private fun Saving(on: Boolean, onCancel: () -> Unit) = CvPortal(on) { p ->
    var long by remember(on) { mutableStateOf(false) }
    LaunchedEffect(on) { if (on) { delay(300); long = true } }
    CvBack(on) { if (long) onCancel() }
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures {} }, Alignment.Center) {
        if (long) Box(Modifier.graphicsLayer { alpha = p.progress }.background(Cv.colors.menu, CircleShape).padding(16.dp).semantics { contentDescription = "저장 중" }) { Spinner() }
    }
}
