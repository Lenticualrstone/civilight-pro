package app.civilight.pro.core.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.civilight.pro.core.designsystem.CvIcons
import app.civilight.pro.core.model.ColorValues
import java.io.File
import kotlin.math.roundToInt

/**
 * 사진에서 고르기(스포이트, 시안 19 5부 · 사용자 결정 6절 4). 사진 한 장을 받아 한 점을 집는다.
 * - 끌면 손가락 위에 돋보기(약 9배) + 십자선, 가운데 네모가 집는 자리. 손을 떼도 그 자리에 남는다.
 * - 색 = 그 자리 **둘레 5×5 평균**(사진 잡티 · 압축 무늬를 피함, [ColorValues.averageAround]). 그림 좌표로 잰다.
 * - 「이 색 쓰기」 → [onUse](색 고르기로 돌아가 「지금」이 그 색). 「취소」 · 뒤로 가기 → [onCancel].
 * 무대는 늘 먹(사진을 가리지 않게). 돋보기 + 십자선 모양은 참고안을 확인하지 못해 시안이 정한 모양이다.
 * 고를 사진은 쓰는 곳이 정한다(이 문서의 프로필 · 이미지 블록 · 기기 사진 — [EyedropperImages]로 읽음). 사진은 저장하지 않는다.
 *
 * @param minValue 색 고르기의 밝기 아래 한도와 같게(넘겨받은 색이 그 아래면 올려서 돌려준다).
 */
@Composable
fun EyedropperScreen(image: ImageBitmap, onUse: (Long) -> Unit, onCancel: () -> Unit, minValue: Float = 0f) {
    val copy = LocalAppCopy.current
    // 집는 자리(그림 좌표). 처음은 가운데.
    var point by remember(image) { mutableStateOf(IntOffset(image.width / 2, image.height / 2)) }
    var dragging by remember { mutableStateOf(false) }
    val picked = remember(image, point) { ColorValues.clampValue(sampleAverage(image, point.x, point.y), minValue) }

    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BackHandler { onCancel() }
        Column(Modifier.fillMaxSize().background(Stage)) {
            // ── 위 막대 ──
            Row(
                Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).heightIn(min = 56.dp).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onCancel) { Icon(CvIcons.Close, "닫기", tint = OnStage) }
                Text("사진에서 고르기", style = MaterialTheme.typography.titleLarge, color = OnStage)
            }
            Text(
                copy.say("끌어서 한 점을 집어요.", "끌어서 한 점을 집자."),
                style = MaterialTheme.typography.bodyMedium, color = OnStage.copy(alpha = 0.85f),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )

            // ── 사진 무대 ──
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val density = LocalDensity.current
                val boxW = with(density) { maxWidth.toPx() }
                val boxH = with(density) { maxHeight.toPx() }
                val scale = minOf(boxW / image.width, boxH / image.height)
                val dst = Rect(
                    (boxW - image.width * scale) / 2, (boxH - image.height * scale) / 2,
                    (boxW + image.width * scale) / 2, (boxH + image.height * scale) / 2,
                )
                fun toImage(o: Offset) = IntOffset(
                    ((o.x - dst.left) / scale).roundToInt().coerceIn(0, image.width - 1),
                    ((o.y - dst.top) / scale).roundToInt().coerceIn(0, image.height - 1),
                )
                val step = maxOf(1, minOf(image.width, image.height) / 50)
                fun move(dx: Int, dy: Int) { point = IntOffset((point.x + dx * step).coerceIn(0, image.width - 1), (point.y + dy * step).coerceIn(0, image.height - 1)) }
                val loupeR = with(density) { 52.dp.toPx() }
                val gap = with(density) { 34.dp.toPx() }
                Canvas(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(image, scale) { detectTapGestures { point = toImage(it) } }
                        .pointerInput(image, scale) {
                            detectDragGestures(
                                onDragStart = { dragging = true; point = toImage(it) },
                                onDragEnd = { dragging = false },
                                onDragCancel = { dragging = false },
                            ) { c, _ -> c.consume(); point = toImage(c.position) }
                        }
                        .semantics {
                            contentDescription = "사진. 집은 자리 색 ${ColorValues.toHex(picked)}"
                            customActions = listOf(
                                CustomAccessibilityAction("왼쪽으로") { move(-1, 0); true },
                                CustomAccessibilityAction("오른쪽으로") { move(1, 0); true },
                                CustomAccessibilityAction("위로") { move(0, -1); true },
                                CustomAccessibilityAction("아래로") { move(0, 1); true },
                            )
                        },
                ) {
                    drawImage(
                        image,
                        srcOffset = IntOffset.Zero, srcSize = IntSize(image.width, image.height),
                        dstOffset = IntOffset(dst.left.roundToInt(), dst.top.roundToInt()),
                        dstSize = IntSize(dst.width.roundToInt(), dst.height.roundToInt()),
                        filterQuality = FilterQuality.Medium,
                    )
                    val at = Offset(dst.left + (point.x + 0.5f) * scale, dst.top + (point.y + 0.5f) * scale)
                    // 십자 표식(집는 자리)
                    val cr = 14.dp.toPx()
                    drawCircle(Color.Black.copy(alpha = 0.5f), radius = cr + 1.dp.toPx(), center = at, style = Stroke(1.dp.toPx()))
                    drawCircle(Color.White, radius = cr, center = at, style = Stroke(2.dp.toPx()))
                    drawLine(Color.White.copy(alpha = 0.9f), Offset(at.x, at.y - cr - 6.dp.toPx()), Offset(at.x, at.y + cr + 6.dp.toPx()), 2.dp.toPx())
                    drawLine(Color.White.copy(alpha = 0.9f), Offset(at.x - cr - 6.dp.toPx(), at.y), Offset(at.x + cr + 6.dp.toPx(), at.y), 2.dp.toPx())

                    // 돋보기: 끄는 동안 손가락 위(화면 끝이면 안쪽으로). 화면 확대 약 9배.
                    if (dragging) {
                        val zoom = 9f
                        val cx = at.x.coerceIn(loupeR + 4f, size.width - loupeR - 4f)
                        val cy = (at.y - loupeR - gap).let { if (it - loupeR < 0f) at.y + loupeR + gap else it }.coerceIn(loupeR, size.height - loupeR)
                        val center = Offset(cx, cy)
                        val srcHalf = loupeR / (scale * zoom) // 그림 화소 단위 반지름
                        val sx = (point.x + 0.5f - srcHalf)
                        val sy = (point.y + 0.5f - srcHalf)
                        val circle = Path().apply { addOval(Rect(center, loupeR)) }
                        clipPath(circle) {
                            drawRect(Stage, topLeft = Offset(cx - loupeR, cy - loupeR), size = androidx.compose.ui.geometry.Size(loupeR * 2, loupeR * 2))
                            // 그림 밖은 잘라 그리지 않고 먹 바탕으로 남긴다.
                            val x0 = sx.toInt().coerceAtLeast(0); val y0 = sy.toInt().coerceAtLeast(0)
                            val x1 = (sx + srcHalf * 2).toInt().coerceAtMost(image.width - 1); val y1 = (sy + srcHalf * 2).toInt().coerceAtMost(image.height - 1)
                            if (x1 >= x0 && y1 >= y0) {
                                val px = scale * zoom
                                drawImage(
                                    image,
                                    srcOffset = IntOffset(x0, y0), srcSize = IntSize(x1 - x0 + 1, y1 - y0 + 1),
                                    dstOffset = IntOffset((cx - loupeR + (x0 - sx) * px).roundToInt(), (cy - loupeR + (y0 - sy) * px).roundToInt()),
                                    dstSize = IntSize(((x1 - x0 + 1) * px).roundToInt(), ((y1 - y0 + 1) * px).roundToInt()),
                                    filterQuality = FilterQuality.None,
                                )
                            }
                            drawLine(Color.White.copy(alpha = 0.85f), Offset(cx, cy - loupeR), Offset(cx, cy + loupeR), 1.dp.toPx())
                            drawLine(Color.White.copy(alpha = 0.85f), Offset(cx - loupeR, cy), Offset(cx + loupeR, cy), 1.dp.toPx())
                            // 가운데 네모 = 5×5 평균을 내는 자리
                            val sq = maxOf(7.dp.toPx(), 2.5f * scale * zoom)
                            drawRect(Color.Black.copy(alpha = 0.6f), Offset(cx - sq - 1, cy - sq - 1), androidx.compose.ui.geometry.Size(sq * 2 + 2, sq * 2 + 2), style = Stroke(1.dp.toPx()))
                            drawRect(Color.White, Offset(cx - sq, cy - sq), androidx.compose.ui.geometry.Size(sq * 2, sq * 2), style = Stroke(2.dp.toPx()))
                        }
                        drawCircle(Color.Black.copy(alpha = 0.4f), radius = loupeR + 4.dp.toPx(), center = center, style = Stroke(1.dp.toPx()))
                        drawCircle(Color.White, radius = loupeR + 1.5.dp.toPx(), center = center, style = Stroke(3.dp.toPx()))
                    }
                }
            }

            // ── 아래 판: 집은 색 + 취소 / 이 색 쓰기 ──
            Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)) {
                Column(
                    Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)).padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                    ) {
                        ColorSwatchChip(picked, 44.dp, 10.dp)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("집은 색", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                            Text(ColorValues.toHex(picked), style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace))
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("취소") }
                        Button(onClick = { onUse(picked) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("이 색 쓰기") }
                    }
                }
            }
        }
    }
}

/** 스포이트 무대는 라이트 · 다크 모두 먹(사진 색을 바르게 보게 — 홈 무대와 같은 규칙 예외). */
private val Stage = Color(0xFF0D0D0F)
private val OnStage = Color(0xFFEEEEEE)

/** (x, y) 둘레 5×5 평균. 가장자리는 그림 안쪽 화소를 되풀이(필요한 창만 읽음). */
private fun sampleAverage(image: ImageBitmap, x: Int, y: Int): Long {
    val x0 = (x - 2).coerceAtLeast(0); val x1 = (x + 2).coerceAtMost(image.width - 1)
    val y0 = (y - 2).coerceAtLeast(0); val y1 = (y + 2).coerceAtMost(image.height - 1)
    val w = x1 - x0 + 1; val h = y1 - y0 + 1
    val buf = IntArray(w * h)
    image.readPixels(buf, startX = x0, startY = y0, width = w, height = h)
    return ColorValues.averageAround(buf, w, h, x - x0, y - y0)
}

/** 스포이트에 넣을 사진 읽기(메인 스레드에서 부르지 않는다). 사진은 저장하지 않는다. */
object EyedropperImages {
    /** 기기 사진(시스템 사진 선택기 `PickVisualMedia`로 받은 주소). EXIF 방향 반영, 긴 변 ≤ 2048. */
    fun fromUri(context: Context, uri: Uri): ImageBitmap? = runCatching { PhotoDecode.decode(context, uri)?.asImageBitmap() }.getOrNull()

    /** 프로젝트 안 사진 파일(프로필 · 이미지 블록 — `ProjectStore.imageFile`). */
    fun fromFile(file: File): ImageBitmap? = runCatching { BitmapFactory.decodeFile(file.path)?.asImageBitmap() }.getOrNull()
}
