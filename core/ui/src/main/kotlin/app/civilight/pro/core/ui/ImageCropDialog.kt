package app.civilight.pro.core.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.civilight.pro.core.data.ProjectStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.civilight.pro.core.data.imageFile
import app.civilight.pro.core.data.saveImage

/**
 * 사진 하나를 골라(또는 이미 있는 그림을 다시) 자르고 저장한다. 위키 이미지 블록이 쓴다.
 * - [recropPath]가 없으면 열리자마자 사진 고르기(Photo Picker, 저장소 권한 없음). 고르지 않고 닫으면 [onDismiss].
 * - 있으면 그 그림을 자르기 화면에 바로 띄운다(「다시 자르기」 — 저장된 그림 안에서만 자를 수 있다).
 * - 완료하면 `media/<sha256>.webp`에 저장하고 [onSaved]에 그 경로.
 */
@Composable
fun ImageCropDialog(
    store: ProjectStore,
    outW: Int,
    outH: Int,
    recropPath: String? = null,
    maxEdge: Int = 1600,
    onDismiss: () -> Unit,
    onSaved: (String) -> Unit,
) {
    val context = LocalContext.current
    val copy = LocalAppCopy.current
    val scope = rememberCoroutineScope()
    var picked by rememberSaveable { mutableStateOf<Uri?>(null) }
    var asked by rememberSaveable { mutableStateOf(false) }
    var crop by remember { mutableStateOf<CropState?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) onDismiss() else picked = uri
    }
    LaunchedEffect(Unit) {
        if (recropPath == null && !asked) {
            asked = true
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
    }
    LaunchedEffect(picked, recropPath) {
        val bmp: Bitmap? = withContext(Dispatchers.IO) {
            runCatching {
                val uri = picked
                when {
                    uri != null -> PhotoDecode.decode(context, uri)
                    recropPath != null -> store.imageFile(recropPath)?.let { BitmapFactory.decodeFile(it.path) }
                    else -> null
                }
            }.getOrNull()
        }
        if (bmp != null) crop = CropState(bmp, outW, outH)
        else if (picked != null || recropPath != null) error = copy.say("사진을 열지 못했어요. 다른 사진을 선택해 보세요.", "사진을 불러오지 못했군. 다른 사진을 골라 보자.")
    }

    val cropping = crop
    if (cropping == null && error == null) return // 고르는 중(사진 고르기 화면이 위에 있다)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                BackHandler { onDismiss() }
                if (cropping == null) {
                    if (busy) CircularProgressIndicator(Modifier.align(Alignment.Center))
                    else CropScreen(
                        state = CropState(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888), outW, outH),
                        circle = false, busy = false, error = error, onCancel = onDismiss, onDone = onDismiss,
                    )
                    return@Box
                }
                CropScreen(
                    state = cropping,
                    circle = false,
                    busy = busy,
                    error = error,
                    onCancel = onDismiss,
                    onDone = {
                        if (!busy) scope.launch {
                            busy = true
                            error = null
                            runCatching {
                                val out = withContext(Dispatchers.Default) { cropping.render() }
                                store.saveImage(out, maxEdge).also { out.recycle() }
                            }.onSuccess { path -> busy = false; onSaved(path) }
                                .onFailure { busy = false; error = copy.say("저장하지 못했어요. 저장 공간을 확인한 뒤 다시 시도해 주세요.", "저장에 실패했다. 남은 공간을 확인하고 다시 해 보자.") }
                        }
                    },
                )
            }
        }
    }
}
