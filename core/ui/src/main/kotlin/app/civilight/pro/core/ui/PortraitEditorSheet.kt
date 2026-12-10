package app.civilight.pro.core.ui

import app.civilight.pro.core.designsystem.CvSegmented
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.model.CategoryIcon
import app.civilight.pro.core.model.Portrait
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.civilight.pro.core.data.saveImage

/** 그림을 어디에 쓰는지: 모양과 저장 크기가 다르다. */
enum class PortraitUse(val outW: Int, val outH: Int, val maxEdge: Int) {
    /** 인물 · 문서 프로필: 원 틀, 512×512. */
    Profile(512, 512, 1024),
    /** 프로젝트 표지: 16:9 네모 틀, 1200×675. */
    Cover(1200, 675, 1200);

    val aspect: Float get() = outW.toFloat() / outH
}

/** 표지 · 프로필이 화면에 보일 모양. */
/** 서재 책장 표지(3:4) 크기. */
private const val ShelfW = 600
private const val ShelfH = 800
private const val ShelfMaxEdge = 1200

fun PortraitUse.shape(): Shape = if (this == PortraitUse.Profile) CircleShape else RoundedCornerShape(12.dp)

/**
 * 표지 · 프로필 고르기(전체 화면 대화상자). 「사진 | 아이콘」 두 갈래와 「지우기」(기본 모양으로).
 * - 사진: 사진 고르기(Photo Picker, 저장소 권한 없음) → 자르기 · 다듬기 → 완료하면 바로 저장하고 닫힌다.
 * - 아이콘: 아이콘 + 바탕색 → 위 막대 「완료」.
 * [onSave]에 null이 오면 지운 것(이름 첫 글자로 돌아감).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PortraitEditorSheet(
    current: Portrait?,
    fallbackName: String,
    store: ProjectStore,
    use: PortraitUse,
    onDismiss: () -> Unit,
    onSave: (Portrait?) -> Unit,
    defaultIcon: String = if (use == PortraitUse.Profile) CategoryIcon.Person else CategoryIcon.Book,
    /** 처음 열 갈래(true = 아이콘). null이면 지금 표지대로. 표지 하위 화면 「아이콘 · 바탕색」 줄이 씀. */
    startWithIcon: Boolean? = null,
) {
    val what = if (use == PortraitUse.Cover) "표지" else "프로필"
    val copy = LocalAppCopy.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var tab by rememberSaveable { mutableStateOf(if (startWithIcon ?: (current?.icon != null && current.image == null)) 1 else 0) }
    var icon by rememberSaveable { mutableStateOf(current?.icon ?: defaultIcon) }
    var color by rememberSaveable { mutableStateOf(current?.color ?: "slate") }
    var confirmClear by rememberSaveable { mutableStateOf(false) }

    // 고른 사진(접기 · 펼치기로 화면이 다시 만들어져도 남는다) → 읽은 그림 → 자르기.
    var picked by rememberSaveable { mutableStateOf<Uri?>(null) }
    var crop by remember { mutableStateOf<CropState?>(null) }
    // 표지는 두 단계: 1/2 넓은 표지 16:9(개요 머리) → 2/2 선반 표지 3:4(서재 책장), 2는 1의 가운데에 미리 놓인다.
    var shelfCrop by remember { mutableStateOf<CropState?>(null) }
    var widePath by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) { error = null; picked = uri }
    }
    LaunchedEffect(picked) {
        val uri = picked ?: run { crop = null; return@LaunchedEffect }
        busy = true
        val bmp: Bitmap? = withContext(Dispatchers.IO) { runCatching { PhotoDecode.decode(context, uri) }
            .onFailure { android.util.Log.w("Civilight", "사진 읽기 실패: $uri", it) }.getOrNull() }
        busy = false
        if (bmp == null) {
            android.util.Log.w("Civilight", "사진을 읽지 못함: $uri")
            picked = null
            error = copy.say("사진을 열지 못했어요. 다른 사진을 선택해 보세요.", "사진을 불러오지 못했군. 다른 사진을 골라 보자.")
        } else crop = CropState(bmp, use.outW, use.outH)
    }

    fun finishCrop(state: CropState) {
        if (busy) return
        val shelfStep = state === shelfCrop
        scope.launch {
            busy = true
            error = null
            runCatching {
                val out = withContext(Dispatchers.Default) { state.render() }
                store.saveImage(out, if (shelfStep) ShelfMaxEdge else use.maxEdge).also { out.recycle() }
            }.onSuccess { path ->
                busy = false
                when {
                    shelfStep -> onSave(Portrait(image = widePath, shelf = path))
                    use == PortraitUse.Cover -> {
                        widePath = path
                        shelfCrop = CropState(state.src, ShelfW, ShelfH).apply { presetFrom(state) }
                    }
                    else -> onSave(Portrait(image = path))
                }
            }.onFailure {
                busy = false
                error = copy.say("저장하지 못했어요. 저장 공간을 확인한 뒤 다시 시도해 주세요.", "저장에 실패했다. 남은 공간을 확인하고 다시 해 보자.")
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        // 전체 화면: 시스템 막대 밑까지 덮어 뒤 화면이 비치지 않게(안쪽은 safeDrawing 여백).
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                val shelfing = shelfCrop
                if (shelfing != null) {
                    // 2/2에서 뒤로 = 1/2로(넓은 표지는 다시 자르면 새로 저장).
                    BackHandler { shelfCrop = null; widePath = null }
                    CropScreen(
                        state = shelfing,
                        circle = false,
                        busy = busy,
                        error = error,
                        onCancel = { shelfCrop = null; widePath = null },
                        onDone = { finishCrop(shelfing) },
                        title = "표지 자르기 · 2/2 선반 표지 3:4",
                        doneLabel = "완료",
                        hint = copy.say(
                            "${copy.library} 책장에 보일 세로 표지예요. 1에서 선택한 자리의 가운데에 미리 놓았어요. 그대로 두려면 「완료」만 누르세요.",
                            "${copy.library} 책장에 보일 세로 표지. 1에서 고른 자리 가운데에 미리 놓아 두었다. 그대로 둘 거면 「완료」만 누르면 된다.",
                        ),
                    )
                    return@Box
                }
                val cropping = crop
                if (cropping != null) {
                    BackHandler { picked = null }
                    val cover = use == PortraitUse.Cover
                    CropScreen(
                        state = cropping,
                        circle = use == PortraitUse.Profile,
                        busy = busy,
                        error = error,
                        onCancel = { picked = null },
                        onDone = { finishCrop(cropping) },
                        title = if (cover) "표지 자르기 · 1/2 넓은 표지 16:9" else "사진 자르기",
                        doneLabel = if (cover) "다음" else "완료",
                        hint = if (cover) copy.say(
                            "개요 상단에 보일 넓은 표지예요. 틀을 끌어 옮기고, 두 손가락으로 확대하세요.",
                            "개요 상단에 보일 넓은 표지. 틀을 끌어 옮기고, 두 손가락으로 확대해 보자.",
                        ) else null,
                    )
                    return@Box
                }
                Column(Modifier.fillMaxSize()) {
                    EditorBar(
                        title = what,
                        closeLabel = "닫기",
                        onClose = onDismiss,
                        action = {
                            if (tab == 1) TextButton(
                                onClick = { onSave(Portrait(icon = icon, color = color)) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) { Text("완료") }
                        },
                    )
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            CvSegmented(listOf("사진", "아이콘"), tab, { tab = it }, Modifier.fillMaxWidth().padding(vertical = 8.dp))
                            Spacer(Modifier.height(16.dp))
                            val previewMod = if (use == PortraitUse.Cover) Modifier.fillMaxWidth(0.8f).aspectRatio(use.aspect) else Modifier.size(128.dp)
                            if (tab == 0) {
                                PortraitView(
                                    portrait = current?.takeIf { it.image != null },
                                    fallbackName = fallbackName,
                                    store = store,
                                    modifier = previewMod,
                                    shape = use.shape(),
                                    contentDescription = if (current?.image != null) "지금 $what 사진" else "$what 사진 없음",
                                )
                                Spacer(Modifier.height(16.dp))
                                Text(
                                    if (use == PortraitUse.Cover) copy.say(
                                        "사진을 선택하면 넓은 표지(16:9), 이어서 선반 표지(3:4) 순서로 자르고 밝기 · 대비를 보정해요.",
                                        "사진을 고르면 넓은 표지(16:9), 이어서 선반 표지(3:4) 순으로 자르고 밝기 · 대비를 보정한다.",
                                    )
                                    else copy.say(
                                        "사진을 선택하면 원 안에 맞춰 자르고 밝기 · 대비를 보정할 수 있어요.",
                                        "사진을 고르면 원 안에 맞춰 자르고 밝기 · 대비를 보정할 수 있다.",
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                error?.let {
                                    Spacer(Modifier.height(8.dp))
                                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                                }
                                Spacer(Modifier.height(16.dp))
                                Button(
                                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                    enabled = !busy,
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Icon(Icons.Outlined.PhotoLibrary, null)
                                    Spacer(Modifier.size(8.dp))
                                    Text(if (busy) "사진 여는 중…" else if (current?.image != null) "다른 사진 선택" else "사진 선택")
                                }
                            } else {
                                PortraitView(
                                    portrait = Portrait(icon = icon, color = color),
                                    fallbackName = fallbackName,
                                    store = null,
                                    modifier = previewMod,
                                    shape = use.shape(),
                                    contentDescription = "미리 보기: ${PortraitIcons.label(icon)}, ${PortraitPalette.label(color)} 바탕",
                                )
                                Spacer(Modifier.height(20.dp))
                                SubLabel("아이콘")
                                FlowRow(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    PortraitIcons.All.forEach { key -> IconCell(key, key == icon) { icon = key } }
                                }
                                Spacer(Modifier.height(16.dp))
                                SubLabel("바탕색")
                                FlowRow(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    PortraitPalette.All.forEach { key -> ColorCell(key, key == color) { color = key } }
                                }
                            }
                            Spacer(Modifier.height(24.dp))
                            if (current != null) TextButton(
                                onClick = { confirmClear = true },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) { Text("삭제 · 기본 모양으로") }
                            Spacer(Modifier.height(16.dp))
                        }
                    }
                }
            }
        }

        if (confirmClear) CvAlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(copy.say("${what.eulReul()} 삭제할까요?", "${what.eulReul()} 지울까?")) },
            text = {
                Text(
                    copy.say(
                        "사진이나 아이콘 대신 이름 첫 글자가 보여요. 사진을 다시 쓰려면 다시 선택해 잘라야 해요.",
                        "사진이나 아이콘 대신 이름 첫 글자가 보인다. 사진을 다시 쓰려면 다시 골라 잘라야 한다.",
                    ),
                )
            },
            confirmButton = { TextButton(onClick = { confirmClear = false; onSave(null) }) { Text("삭제") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("그대로 두기") } },
        )
    }
}

@Composable
private fun SubLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
    )
}

@Composable
private fun IconCell(key: String, selected: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier
            .size(52.dp)
            .clip(shape)
            .then(if (selected) Modifier.border(BorderStroke(2.dp, cs.primary), shape) else Modifier)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = PortraitIcons.label(key) },
        contentAlignment = Alignment.Center,
    ) {
        Icon(PortraitIcons.vector(key), null, tint = if (selected) cs.primary else cs.onSurfaceVariant)
    }
}

@Composable
private fun ColorCell(key: String, selected: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val (bg, _) = PortraitPalette.colors(key)
    Box(
        Modifier
            .size(52.dp)
            .clip(CircleShape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = PortraitPalette.label(key) },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(36.dp)
                .then(if (selected) Modifier.border(BorderStroke(2.dp, cs.primary), CircleShape).padding(4.dp) else Modifier)
                .clip(CircleShape)
                .border(BorderStroke(1.dp, app.civilight.pro.core.designsystem.Cv.colors.hairline), CircleShape)
                .background(bg),
        )
    }
}
