package app.civilight.pro.feature.scenario.impl

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvMotion
import kotlinx.coroutines.delay

/** 순서를 바꾸는 동안의 장 번호. 끄는 동안에는 그대로 있다가, 앉고 나서 바뀐 숫자만 넘어간다. */
@Stable
internal class ChapterNumbers {
    /** 손에 들려 있거나 아직 앉는 중. */
    var busy by mutableStateOf(false)
    private var seen by mutableStateOf<List<String>>(emptyList())
    /** 바뀐 줄들이 차례로 넘어가게: 장 id → 몇 번째로 바뀌는가. */
    private var turns: Map<String, Int> = emptyMap()

    /** 보일 번호(0부터). 처음 보는 장은 놓인 자리 그대로. */
    fun of(id: String, at: Int): Int = seen.indexOf(id).let { if (it < 0) at else it }
    fun turn(id: String): Int = turns[id] ?: 0

    fun take(ids: List<String>) {
        turns = turnsOf(seen, ids)
        seen = ids
    }

    @Composable
    fun Follow(ids: List<String>) {
        val calm = Cv.reducedMotion
        // 장이 생기거나 없어진 것은 순서를 바꾼 것이 아니다 → 바로.
        if (seen.size != ids.size || !seen.containsAll(ids)) take(ids)
        LaunchedEffect(ids, busy) { if (!busy && seen != ids) { if (!calm) delay(320); take(ids) } }
    }
}

/** 번호가 바뀐 장들을 위에서부터 센다. */
internal fun turnsOf(before: List<String>, now: List<String>): Map<String, Int> =
    now.filterIndexed { i, id -> before.getOrNull(i) != id }.withIndex().associate { (n, id) -> id to n }

/** 장의 이름: 번호와 나머지를 나누어, 바뀐 숫자만 위아래로 8만큼 넘어가며 교대한다. 읽어 주기는 한 줄로 읽는다. */
@Composable
internal fun NumberedTitle(label: String, number: Int, wait: Int) {
    val style = Cv.type.item
    val color = Cv.colors.on
    val n = "$number"
    if (!label.startsWith(n)) { Text(label, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis); return }
    val calm = Cv.reducedMotion
    val far = with(LocalDensity.current) { 8.dp.roundToPx() }
    Row(Modifier.clearAndSetSemantics { text = AnnotatedString(label) }) {
        // 일의 자리부터 세어 두면 9장이 10장이 되어도 끝 숫자는 제 칸에서 바뀐다.
        n.forEachIndexed { i, d ->
            key(n.length - i) {
                AnimatedContent(d, transitionSpec = {
                    if (calm) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    else (slideInVertically(tween(CvMotion.IN, wait + 70)) { far } + fadeIn(tween(CvMotion.IN, wait + 70))) togetherWith (slideOutVertically(tween(CvMotion.OUT, wait)) { -far } + fadeOut(tween(CvMotion.OUT, wait))) using null
                }, label = "장 번호") { Text("$it", style = style, color = color, maxLines = 1) }
            }
        }
        Text(label.removePrefix(n), style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
