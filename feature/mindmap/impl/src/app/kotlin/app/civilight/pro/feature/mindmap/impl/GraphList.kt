package app.civilight.pro.feature.mindmap.impl

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvRow
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.Section
import app.civilight.pro.core.ui.Tones
import app.civilight.pro.core.ui.pagePadding

/**
 * 리스트로 보기: 관계마다 한 줄. 누르면 관계도의 그 자리로 간다. 읽어 주기와 키보드로 관계를 차례로 볼 수 있는 길이기도 하다.
 */
@Composable
internal fun GraphList(g: Graph, lines: List<Line>, cards: Map<String, CardInfo>, store: ProjectStore, tones: Tones, list: LazyListState) {
    val rows = remember(lines, cards) { lines.filter { it.a in cards && it.b in cards } }
    val alone = remember(rows, cards) { val used = rows.flatMapTo(HashSet()) { listOf(it.a, it.b) }; cards.values.filter { it.id !in used } }
    LazyColumn(Modifier.fillMaxSize(), list, pagePadding()) {
        if (rows.isEmpty()) item("~없음") { Text("관계 없음 · 카드를 골라 연결", Modifier.padding(vertical = 20.dp), style = Cv.type.note, color = Cv.colors.sub) }
        itemsIndexed(rows, { _, l -> l.id }) { i, l ->
            val a = cards.getValue(l.from); val b = cards.getValue(l.to)
            val read = "${a.name}${if (l.mutual) "," else "에서"} ${b.name}${if (l.label.isEmpty()) "" else ", ${l.label}"}"
            CvRow(
                "${a.name} · ${b.name}", Modifier.semantics {
                    contentDescription = read
                    // 판의 선은 그림이라 읽어 주기로 누를 수 없다. 선의 메뉴에 있는 일을 줄에서 한다.
                    if (g.canEdit) customActions = buildList {
                        add(CustomAccessibilityAction("이름 변경") { g.renameListed(l.id); true })
                        if (!l.mutual) add(CustomAccessibilityAction("방향 전환") { g.flip(l.id); true })
                        add(CustomAccessibilityAction("연결 끊기") { g.askCut(l.id); true })
                    }
                },
                onClick = { g.showLine(l.id) },
                lead = {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        CardMark(a, store, tones)
                        Icon(if (l.mutual) Ic.Swap else Ic.Right, null, Modifier.size(16.dp), tint = Cv.colors.sub)
                        CardMark(b, store, tones)
                    }
                },
                desc = l.label.ifEmpty { "이름 없는 관계" }, line = i > 0,
            )
        }
        if (alone.isNotEmpty()) {
            item("~홀로") { Section("이어지지 않은 카드", Modifier.padding(top = if (rows.isEmpty()) 0.dp else 24.dp)) }
            itemsIndexed(alone, { _, c -> c.id }) { i, c -> CvRow(c.name, onClick = { g.showListed(c.id) }, lead = { CardMark(c, store, tones) }, desc = c.desc, line = i > 0, minHeight = 64.dp) }
        }
    }
}
