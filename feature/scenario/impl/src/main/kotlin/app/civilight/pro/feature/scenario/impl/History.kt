package app.civilight.pro.feature.scenario.impl

import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateListOf

/** 되돌릴 수 있는 만큼. 위키의 페이지와 같다. */
private const val Steps = 100

/**
 * 이 장에서 한 일. 위 막대의 「되돌리기」는 마지막 것부터 하나씩, 알림의 「되돌리기」는 그 알림의 것을 꺼낸다.
 * 어느 쪽으로 꺼내든 한 번뿐이다. 그 사이 다른 곳에서 바뀌었는지는 되돌리는 일이 스스로 본다.
 */
@Stable
internal class History {
    /** [text] = 이 일을 알린 글(없으면 알리지 않은 일). */
    class Step(val text: String?, val back: () -> Unit)

    private val past = mutableStateListOf<Step>()
    val canUndo: Boolean get() = past.isNotEmpty()

    fun add(text: String? = null, back: () -> Unit): Step = Step(text, back).also {
        past += it
        if (past.size > Steps) past.removeAt(0)
    }

    /** 마지막 일을 되돌리고 그것을 돌려준다. */
    fun undo(): Step? = past.removeLastOrNull()?.also { it.back() }

    /** 아직 되돌리지 않았으면 되돌린다. */
    fun undo(step: Step) { if (drop(step)) step.back() }

    /** 다른 길로 이미 되돌렸다. */
    fun drop(step: Step): Boolean = past.indexOfLast { it === step }.let { if (it >= 0) past.removeAt(it); it >= 0 }
}
