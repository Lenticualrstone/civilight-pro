package app.civilight.pro.feature.mindmap.impl

import androidx.compose.ui.geometry.Offset
import app.civilight.pro.core.data.MapView
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.WikiPage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlin.test.assertNotNull

private val pages = List(5) { WikiPage("p$it", Category.Character, "이름$it") }

internal class Memory(var now: Board) : Shelf {
    override val note = false
    override var shut = false
    override fun read() = now
    override fun write(old: Board, new: Board): Boolean { now = new; return true }
}

/** n0–n4가 가로로 200씩. n0 → n1 「스승」, n1 ↔ n2 「동료」. */
internal class Desk {
    private var next = 0
    val shelf = Memory(pages.indices.fold(Board(blankMap(), pages.associate { it.id to emptyList() })) { b, i -> b.put(Item.Page(pages[i]), i * 200f, 0f, "n$i") }
        .joined("n0", "n1", "스승", Way.Out) { "e${next++}" }.joined("n1", "n2", "동료", Way.Both) { "e${next++}" })
    val told = ArrayList<String>(); var undo: () -> Unit = {}; var yes: () -> Unit = {}
    val scope = CoroutineScope(Dispatchers.Unconfined)
    val state = GraphState(1f, scope).also { it.view.reduced = true; it.view.resize(1000f, 800f) }
    val g = Graph(GraphDesk(shelf), state, Kept(), scope, object : Outside {
        override fun tell(text: String, action: String?, onAction: () -> Unit) { told += text; if (action != null) undo = onAction }
        override fun ask(title: String, body: String, action: String, danger: Boolean, onConfirm: () -> Unit) { yes = onConfirm }
        override fun buzz(strong: Boolean) {}
    }).also { it.canEdit = true }

    init { flow(); state.view.open(MapView(400f, 0f, 1f)); rest() }
    /** 화면이 하는 일: 저장된 것을 판에 들이고, 고른 것을 알리고, 몇 장면을 보낸다. */
    fun flow() {
        state.sync(cardsOf(shelf.now.map, pages.associateBy { it.id }, emptyMap(), Category.Defaults, CardWords("원고", "메모", "보관")), { Tile(60f, 28f) }, linesOf(shelf.now.map), { s, _ -> Label(s.length * 12, 20, null) }, g.takeGive(), jump = !state.view.ready)
        g.settle(); state.focusOn(g.kept.picked, g.grips)
    }
    fun rest(frames: Int = 240) { flow(); repeat(frames) { state.tick() } }
    fun dim(id: String) = state.nodes.getValue(id).dim
    fun line(label: String) = linesOf(shelf.now.map).first { it.label == label }
    fun at(x: Float, y: Float = 0f) = Offset(state.view.screenX(x), state.view.screenY(y))
    fun dot(side: Int) = assertNotNull(state.tie.dotAt(at(state.tie.owner!!.x + side * 60f)))
    /** 두 번 누름이 아닌 것으로 가려져 고름이 풀릴 때까지. */
    fun freed() { val end = System.nanoTime() + 5_000_000_000; while (g.kept.picked != null && System.nanoTime() < end) Thread.sleep(10); rest() }
    /** 풀릴 것이었으면 풀렸을 만큼. */
    fun later() { Thread.sleep(DOUBLE + 200); rest() }
}
