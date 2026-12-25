package app.civilight.pro.feature.scenario.impl

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import app.civilight.pro.core.designsystem.CvMotion
import kotlin.math.roundToInt

/** 목록에서 빠졌지만 아직 접히는 중인 줄. [prev] = 바로 앞에 있던 블록. */
internal data class Gone(val line: Line, val prev: String?)

/** [before]에서 빠진 줄들. 한꺼번에 [MANY] 넘게 빠졌으면(다른 곳에서 고친 것 등) 접지 않는다. */
internal fun goneFrom(before: List<Line>, now: List<Line>): List<Gone> {
    if (before.isEmpty()) return emptyList()
    val here = now.mapTo(HashSet()) { it.block.id }
    val out = before.mapIndexedNotNull { i, l -> if (l.block.id in here) null else Gone(l, before.getOrNull(i - 1)?.block?.id) }
    return if (out.size > MANY) emptyList() else out
}

/** 접히는 줄을 있던 자리에 끼운 목록. 앞 블록도 없어졌으면 맨 앞이 아니라 접히는 그 줄의 뒤. */
internal fun withGone(now: List<Line>, gone: List<Gone>): List<Line> {
    if (gone.isEmpty()) return now
    val out = now.toMutableList()
    val left = gone.filterTo(ArrayList()) { g -> now.none { it.block.id == g.line.block.id } }
    while (left.isNotEmpty()) {
        val g = left.firstOrNull { g -> g.prev == null || out.any { it.block.id == g.prev } } ?: left.first()
        left.remove(g)
        out.add(out.indexOfFirst { it.block.id == g.prev } + 1, g.line)
    }
    return out
}

private const val MANY = 3

/** 지운 블록은 제자리에서 접히고 아래가 메우며, 되돌리면 같은 자리에서 다시 펼쳐진다. 접히던 중에 되돌리면 그 높이에서 다시 벌어진다. */
@Stable
internal class Folds {
    class Fold(val gone: Gone, open: Float) { val open = Animatable(open); var leaving by mutableStateOf(open > 0.5f) }

    private val all = mutableStateMapOf<String, Fold>()
    /** 이 화면에서 접혀 나간 블록. 돌아오면 펼친다. */
    private val closed = HashSet<String>()
    private var last: List<Line> = emptyList()

    val any: Boolean get() = all.isNotEmpty()
    fun of(id: String): Fold? = all[id]
    fun leaving(id: String): Boolean = all[id]?.leaving == true

    /** 블록이 바뀐 바로 그때(화면을 짜는 중에) 부른다 — 한 장면이라도 비거나 겹치지 않게. */
    fun turn(now: List<Line>, calm: Boolean) {
        val was = last
        last = now
        if (calm) { all.clear(); return }
        for (g in goneFrom(was, now)) { val f = all[g.line.block.id]; if (f == null) all[g.line.block.id] = Fold(g, 1f) else f.leaving = true }
        for (l in now) { val id = l.block.id; val f = all[id]; if (f != null) f.leaving = false else if (closed.remove(id)) all[id] = Fold(Gone(l, null), 0f) }
    }

    fun shown(now: List<Line>): List<Line> = withGone(now, all.values.filter { it.leaving }.map { it.gone })

    /** 높이를 움직이는 손. 줄이 화면 밖으로 밀려나도 끝까지 접히게 목록 바깥에 둔다. */
    @Composable
    fun Run() {
        for ((id, f) in all.toMap()) key(id, f) {
            LaunchedEffect(f.leaving) {
                f.open.animateTo(if (f.leaving) 0f else 1f, CvMotion.normal(0.002f))
                if (f.leaving) closed += id
                if (all[id] === f) all.remove(id)
            }
        }
    }
}

/** 줄의 높이를 접는다. 글은 한 번 잰 그대로 두고 보이는 높이만 줄인다. */
internal fun Modifier.folding(f: Folds.Fold?): Modifier = if (f == null) this else clipToBounds().layout { m, c ->
    val p = m.measure(c)
    val v = f.open.value.coerceIn(0f, 1f)
    layout(p.width, (p.height * v).roundToInt()) { p.placeWithLayer(0, 0) { alpha = (f.open.value * 1.25f).coerceIn(0f, 1f) } }
}
