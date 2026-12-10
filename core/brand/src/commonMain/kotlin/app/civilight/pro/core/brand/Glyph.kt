package app.civilight.pro.core.brand

import org.jetbrains.compose.resources.DrawableResource
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import kotlin.math.abs

/** 스플래시에서 따로 움직이는 묶음(motion.py GLYPH_KEYS 중 실제로 움직이는 것). */
internal enum class Part { FLAME, CORE, NIB, CUT, SLIT, HOLE, PAGE_L, PAGE_R }

/** 그림 한 조각 또는 움직임 묶음. 좌표는 모두 108dp 적응형 아이콘 캔버스. */
internal sealed interface Item

/** 경로 하나. [clip] = 이 경로만 자르는 사각형(왼 · 위 · 오른 · 아래), 기본 아이콘 장면에서 불꽃/펜촉을 나눌 때. */
internal class Sh(private val d: String, color: Long, val clip: FloatArray? = null) : Item {
    val color = Color(color)
    val path: Path by lazy { PathParser().parsePathString(d).toPath() }
}

/** 움직임 묶음. ([ox], [oy]) = 변형 원점(CSS transform-origin을 캔버스 좌표로 푼 값). */
internal class Gr(val part: Part, val ox: Float, val oy: Float, val items: List<Item>) : Item

/**
 * 아이콘 하나의 그림.
 * [bg] = 바탕(원) 색, [drop] = 떨어지는 방울 색, [scale] = 그림 전체를 (54, 54) 기준으로 줄이는 배율(책 아이콘 0.88),
 * [fg] = 런처 아이콘 전경 벡터 리소스.
 */
internal class Glyph(bg: Long, drop: Long, val scale: Float, val fg: DrawableResource, val items: List<Item>) {
    val bg = Color(bg)
    val drop = Color(drop)
}

internal fun glyphOf(id: String): Glyph = BrandGlyphs[AppIcons.byId(id).id] ?: BrandGlyphs.getValue(AppIcons.DEFAULT_ID)

/** 한 순간의 변형. CSS의 translate → scale → rotate 순서, 원점은 묶음마다. */
internal data class Tf(
    val tx: Float = 0f,
    val ty: Float = 0f,
    val sx: Float = 1f,
    val sy: Float = 1f,
    val rot: Float = 0f,
    val alpha: Float = 1f,
) {
    val invisible: Boolean get() = alpha <= 0.001f || abs(sx) < 1e-4f || abs(sy) < 1e-4f

    companion object {
        val Identity = Tf()
    }
}

/** [tf] 변형을 원점 ([ox], [oy]) 기준으로 걸고 [block]을 그린다. */
internal inline fun DrawScope.transformed(tf: Tf, ox: Float, oy: Float, block: DrawScope.() -> Unit) {
    if (tf == Tf.Identity) {
        block()
        return
    }
    withTransform({
        translate(tf.tx, tf.ty)
        scale(tf.sx, tf.sy, Offset(ox, oy))
        rotate(tf.rot, Offset(ox, oy))
    }) { block() }
}

/** 묶음 층의 범위(캔버스 좌표, 넉넉히). */
private val LayerBounds = Rect(-108f, -108f, 216f, 216f)

/** 그림 조각들을 원래 순서대로 그린다. [pose] = 묶음별 지금 변형(움직임 없는 묶음은 Identity). */
internal fun DrawScope.drawItems(items: List<Item>, alpha: Float, pose: (Part) -> Tf) {
    for (item in items) {
        when (item) {
            is Sh -> {
                val c = item.clip
                if (c == null) drawPath(item.path, item.color, alpha = alpha)
                else clipRect(c[0], c[1], c[2], c[3]) { drawPath(item.path, item.color, alpha = alpha) }
            }
            is Gr -> {
                val tf = pose(item.part)
                if (tf.invisible) continue
                transformed(tf, item.ox, item.oy) {
                    if (tf.alpha < 0.999f) {
                        // 묶음 투명도는 CSS처럼 묶음 전체에 한 번(바탕색 빈자리 아래로 불꽃이 비치지 않게)
                        drawIntoCanvas { it.saveLayer(LayerBounds, Paint().apply { this.alpha = tf.alpha }) }
                        drawItems(item.items, alpha, pose)
                        drawIntoCanvas { it.restore() }
                    } else {
                        drawItems(item.items, alpha, pose)
                    }
                }
            }
        }
    }
}

/** 아이콘 그림 전체(바탕은 빼고). 책 아이콘의 0.88 줄임도 여기서. */
internal fun DrawScope.drawGlyph(glyph: Glyph, alpha: Float = 1f, pose: (Part) -> Tf = { Tf.Identity }) {
    transformed(Tf(sx = glyph.scale, sy = glyph.scale), 54f, 54f) { drawItems(glyph.items, alpha, pose) }
}
