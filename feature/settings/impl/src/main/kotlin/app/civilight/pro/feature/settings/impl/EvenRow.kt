package app.civilight.pro.feature.settings.impl

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp

/** 같은 폭으로 나란히, 사이 8. 글이 커서 하나라도 잘리면 모두 위아래로. */
@Composable
internal fun EvenRow(modifier: Modifier = Modifier, content: @Composable () -> Unit) = Layout(content, modifier.fillMaxWidth()) { ms, cons ->
    val gap = 8.dp.roundToPx()
    val each = (cons.maxWidth - gap * (ms.size - 1)) / ms.size
    if (ms.all { it.maxIntrinsicWidth(Constraints.Infinity) <= each }) {
        val ps = ms.map { it.measure(Constraints(minWidth = each, maxWidth = each)) }
        layout(cons.maxWidth, ps.maxOf { it.height }) { ps.forEachIndexed { i, p -> p.place(i * (each + gap), 0) } }
    } else {
        val ps = ms.map { it.measure(Constraints(minWidth = cons.maxWidth, maxWidth = cons.maxWidth)) }
        layout(cons.maxWidth, ps.sumOf { it.height } + gap * (ps.size - 1)) { var y = 0; for (p in ps) { p.place(0, y); y += p.height + gap } }
    }
}
