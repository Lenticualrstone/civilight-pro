package app.civilight.pro.core.ui

// 자르기 화면의 동작(두 손가락 확대 · 끌어 옮기기 · 90° 돌리기 · 미세 기울기 · 원/사각 틀)은
// uCrop(Yalantis, Apache-2.0)과 Compose-Cropper(SmartToolFactory, MIT)의 사용 방식을 참고했다.
// 코드는 가져오지 않았고 Compose + android.graphics만으로 새로 썼다.

import android.graphics.Bitmap
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.RotateLeft
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 자르기 상태. 화면 미리보기와 저장이 같은 [matrix]를 쓴다(보이는 그대로 저장).
 * 좌표: 틀(frame)의 왼쪽 위가 원점. [offset] = 그림 중심이 틀 중심에서 떨어진 거리(px).
 */
internal class CropState(val src: Bitmap, val outW: Int, val outH: Int) {
    val aspect = outW.toFloat() / outH

    /** 90° 돌린 횟수(0..3). */
    var quarter by mutableIntStateOf(0)
        private set
    /** 미세 기울기(−15..15°). */
    var fine by mutableFloatStateOf(0f)
        private set
    /** 틀을 꽉 채우는 최소 배율에 곱하는 확대(1..[MAX_ZOOM]). */
    var zoom by mutableFloatStateOf(1f)
        private set
    var offset by mutableStateOf(Offset.Zero)
        private set
    /** 다듬기: 밝기 −1..1, 대비 0.5..1.5. */
    var brightness by mutableFloatStateOf(0f)
    var contrast by mutableFloatStateOf(1f)

    /** 화면 안 틀 자리(캔버스 좌표). */
    var frameRect by mutableStateOf(Rect.Zero)
        private set

    val degrees: Float get() = quarter * 90f + fine

    /** 처음 틀이 놓일 때 한 번 맞출 자리(표지 2/2: 1/2에서 고른 자리의 가운데). */
    private var preset: Preset? = null

    private class Preset(val quarter: Int, val fine: Float, val srcHeight: Float, val offsetPerScale: Offset, val brightness: Float, val contrast: Float)

    /**
     * 이 자르기를 [from]이 고른 자리에 맞춰 둔다: 같은 회전 · 다듬기, 틀 높이 = [from] 틀이 덮은 원본 높이,
     * 틀 가운데 = [from] 틀 가운데. 틀이 놓이면(setFrame) 적용한다.
     */
    fun presetFrom(from: CropState) {
        val sc = from.scale
        if (sc <= 0f || from.frameRect.height <= 0f) return
        preset = Preset(from.quarter, from.fine, from.frameRect.height / sc, from.offset / sc, from.brightness, from.contrast)
    }

    fun setFrame(r: Rect) {
        frameRect = r
        preset?.takeIf { r.width > 0f }?.let { p ->
            preset = null
            quarter = p.quarter; fine = p.fine; brightness = p.brightness; contrast = p.contrast
            zoom = 1f
            val base = scale
            zoom = (r.height / p.srcHeight / base).coerceIn(1f, MAX_ZOOM)
            offset = p.offsetPerScale * scale
        }
        clamp()
    }

    /** 틀(회전한 그림 축 기준)의 둘레 상자 크기. */
    private fun bounds(): Pair<Float, Float> {
        val t = Math.toRadians(degrees.toDouble())
        val c = abs(cos(t)).toFloat()
        val s = abs(sin(t)).toFloat()
        val fw = frameRect.width
        val fh = frameRect.height
        return (fw * c + fh * s) to (fw * s + fh * c)
    }

    val scale: Float
        get() {
            if (frameRect.width <= 0f) return 1f
            val (bw, bh) = bounds()
            return max(bw / src.width, bh / src.height) * zoom
        }

    /** 그림이 늘 틀을 덮도록 [offset]을 묶는다. */
    private fun clamp() {
        if (frameRect.width <= 0f) return
        val t = Math.toRadians(degrees.toDouble())
        val cs = cos(t).toFloat()
        val sn = sin(t).toFloat()
        val (bw, bh) = bounds()
        val sc = scale
        val limX = max(0f, (src.width * sc - bw) / 2f)
        val limY = max(0f, (src.height * sc - bh) / 2f)
        // 틀 중심(그림 중심 기준)을 그림 축으로 돌린다: c = R(−θ)(−offset)
        val px = -offset.x
        val py = -offset.y
        val cx = (px * cs + py * sn).coerceIn(-limX, limX)
        val cy = (-px * sn + py * cs).coerceIn(-limY, limY)
        // 되돌린다: offset = −R(θ)c
        offset = Offset(-(cx * cs - cy * sn), -(cx * sn + cy * cs))
    }

    /** [pivot](틀 중심 기준)을 축으로 [factor]배. */
    fun zoomBy(factor: Float, pivot: Offset = Offset.Zero) {
        val next = (zoom * factor).coerceIn(1f, MAX_ZOOM)
        val k = next / zoom
        zoom = next
        offset = pivot + (offset - pivot) * k
        clamp()
    }

    fun setZoomTo(value: Float) = zoomBy(value / zoom)

    fun panBy(delta: Offset) {
        offset += delta
        clamp()
    }

    fun rotateQuarter(step: Int) {
        quarter = (quarter + step).mod(4)
        clamp()
    }

    fun setFineAngle(value: Float) {
        fine = value.coerceIn(-MAX_FINE, MAX_FINE)
        clamp()
    }

    fun reset() {
        quarter = 0; fine = 0f; zoom = 1f; offset = Offset.Zero
        brightness = 0f; contrast = 1f
        clamp()
    }

    /** 원본 픽셀 → 틀 좌표. */
    fun matrix(): Matrix = Matrix().apply {
        postTranslate(-src.width / 2f, -src.height / 2f)
        postScale(scale, scale)
        postRotate(degrees)
        postTranslate(frameRect.width / 2f + offset.x, frameRect.height / 2f + offset.y)
    }

    val adjusted: Boolean get() = brightness != 0f || contrast != 1f

    fun paint(): Paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply {
        if (adjusted) {
            val c = contrast
            val t = (1f - c) * 128f + brightness * 64f
            colorFilter = ColorMatrixColorFilter(
                floatArrayOf(
                    c, 0f, 0f, 0f, t,
                    0f, c, 0f, 0f, t,
                    0f, 0f, c, 0f, t,
                    0f, 0f, 0f, 1f, 0f,
                ),
            )
        }
    }

    /** 틀 안을 [outW]×[outH]로 그린다. 원 틀이어도 네모로 저장한다(원은 보여 줄 때 자른다). */
    fun render(): Bitmap {
        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(out)
        val m = matrix().apply { postScale(outW / frameRect.width, outH / frameRect.height) }
        canvas.drawBitmap(src, m, paint())
        return out
    }

    companion object {
        const val MAX_ZOOM = 8f
        const val MAX_FINE = 15f
    }
}

/** 사진 자르기 · 다듬기 화면(전체 화면 대화상자 안). */
@Composable
internal fun CropScreen(
    state: CropState,
    circle: Boolean,
    busy: Boolean,
    error: String?,
    onCancel: () -> Unit,
    onDone: () -> Unit,
    title: String = "사진 자르기",
    doneLabel: String = "완료",
    hint: String? = null,
) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize()) {
        EditorBar(
            title = title,
            closeLabel = "자르기 취소",
            onClose = onCancel,
            action = { TextButton(onClick = onDone, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp)) { Text(if (busy) "저장 중…" else doneLabel) } },
        )
        if (hint != null) Text(hint, color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        if (error != null) Text(error, color = cs.error, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            if (maxWidth >= 600.dp) {
                Row(Modifier.fillMaxSize()) {
                    CropCanvas(state, circle, Modifier.weight(1f).fillMaxHeight())
                    CropControls(state, Modifier.width(340.dp).fillMaxHeight().verticalScroll(rememberScrollState()))
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    CropCanvas(state, circle, Modifier.weight(1f).fillMaxWidth())
                    CropControls(state, Modifier.fillMaxWidth().heightIn(max = 300.dp).verticalScroll(rememberScrollState()))
                }
            }
        }
    }
}

@Composable
private fun CropCanvas(state: CropState, circle: Boolean, modifier: Modifier) {
    val margin = with(LocalDensity.current) { 24.dp.toPx() }
    val stroke = with(LocalDensity.current) { 1.dp.toPx() }
    val shapeName = if (circle) "원" else "네모"
    Canvas(
        modifier
            .clipToBounds()
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .onSizeChanged { sz ->
                val aw = sz.width - margin * 2
                val ah = sz.height - margin * 2
                if (aw <= 0f || ah <= 0f) return@onSizeChanged
                val fw = min(aw, ah * state.aspect)
                val fh = fw / state.aspect
                val left = (sz.width - fw) / 2f
                val top = (sz.height - fh) / 2f
                state.setFrame(Rect(left, top, left + fw, top + fh))
            }
            .pointerInput(state) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    val pivot = centroid - state.frameRect.center
                    if (zoom != 1f) state.zoomBy(zoom, pivot)
                    state.panBy(pan)
                }
            }
            .semantics {
                contentDescription = "자르기 영역. ${shapeName} 틀 안이 저장됩니다. 두 손가락으로 확대하고 끌어서 옮기세요."
                val step = { state.frameRect.width * 0.08f }
                customActions = listOf(
                    CustomAccessibilityAction("확대") { state.zoomBy(1.2f); true },
                    CustomAccessibilityAction("축소") { state.zoomBy(1f / 1.2f); true },
                    CustomAccessibilityAction("사진을 위로 옮기기") { state.panBy(Offset(0f, -step())); true },
                    CustomAccessibilityAction("사진을 아래로 옮기기") { state.panBy(Offset(0f, step())); true },
                    CustomAccessibilityAction("사진을 왼쪽으로 옮기기") { state.panBy(Offset(-step(), 0f)); true },
                    CustomAccessibilityAction("사진을 오른쪽으로 옮기기") { state.panBy(Offset(step(), 0f)); true },
                )
            },
    ) {
        val r = state.frameRect
        if (r.width <= 0f) return@Canvas
        drawIntoCanvas { c ->
            val nc = c.nativeCanvas
            val save = nc.save()
            nc.translate(r.left, r.top)
            nc.drawBitmap(state.src, state.matrix(), state.paint())
            nc.restoreToCount(save)
        }
        // 틀 바깥은 어둡게(틀 안만 저장된다는 표시).
        val scrim = Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(Rect(Offset.Zero, size))
            if (circle) addOval(r) else addRect(r)
        }
        drawPath(scrim, Color.Black.copy(alpha = 0.55f))
        val line = Color.White.copy(alpha = 0.85f)
        if (circle) drawOval(line, r.topLeft, r.size, style = Stroke(stroke))
        else drawRect(line, r.topLeft, r.size, style = Stroke(stroke))
    }
}

@Composable
private fun CropControls(state: CropState, modifier: Modifier) {
    var adjust by rememberSaveable { mutableStateOf(state.adjusted) }
    Column(modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        LabeledSlider(
            label = "확대",
            valueText = "${(state.zoom * 100).roundToInt()}%",
            value = state.zoom,
            range = 1f..CropState.MAX_ZOOM,
            onChange = { state.setZoomTo(it) },
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { state.rotateQuarter(-1) }) { Icon(Icons.Outlined.RotateLeft, "왼쪽으로 90도 돌리기") }
            Column(Modifier.weight(1f)) {
                LabeledSlider(
                    label = "기울기",
                    valueText = "${state.fine.roundToInt()}°",
                    value = state.fine,
                    range = -CropState.MAX_FINE..CropState.MAX_FINE,
                    onChange = { state.setFineAngle(it) },
                )
            }
            IconButton(onClick = { state.rotateQuarter(1) }) { Icon(Icons.Outlined.RotateRight, "오른쪽으로 90도 돌리기") }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilterChip(
                selected = adjust,
                onClick = { adjust = !adjust },
                label = { Text("다듬기") },
                leadingIcon = { Icon(Icons.Outlined.Tune, null) },
                modifier = Modifier.heightIn(min = 48.dp),
            )
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { state.reset() }, modifier = Modifier.heightIn(min = 48.dp)) { Text("원래대로") }
        }
        if (adjust) {
            LabeledSlider(
                label = "밝기",
                valueText = "%+d".format((state.brightness * 100).roundToInt()),
                value = state.brightness,
                range = -1f..1f,
                onChange = { state.brightness = it },
            )
            LabeledSlider(
                label = "대비",
                valueText = "${(state.contrast * 100).roundToInt()}%",
                value = state.contrast,
                range = 0.5f..1.5f,
                onChange = { state.contrast = it },
            )
        }
    }
}

@Composable
private fun LabeledSlider(label: String, valueText: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Text(valueText, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.semantics {
                contentDescription = label
                stateDescription = valueText
            },
        )
    }
}

/** 편집 대화상자 위 막대: 닫기 · 제목 · 오른쪽 동작. */
@Composable
internal fun EditorBar(title: String, closeLabel: String, onClose: () -> Unit, action: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose) { Icon(app.civilight.pro.core.designsystem.CvIcons.Close, closeLabel) }
        Box(Modifier.weight(1f).padding(horizontal = 4.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1)
        }
        action()
    }
}
