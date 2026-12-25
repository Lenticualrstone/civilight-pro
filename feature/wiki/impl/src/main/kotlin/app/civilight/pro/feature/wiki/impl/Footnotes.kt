package app.civilight.pro.feature.wiki.impl

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.BalloonGap
import app.civilight.pro.core.designsystem.BalloonState
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvBalloon
import app.civilight.pro.core.designsystem.EdgeAlign
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.IconBtn
import app.civilight.pro.core.designsystem.LocalOverlay
import app.civilight.pro.core.designsystem.QuietButton
import app.civilight.pro.core.designsystem.RowShape
import app.civilight.pro.core.designsystem.Section
import app.civilight.pro.core.designsystem.bleed
import app.civilight.pro.core.designsystem.tap
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.ui.paperBottom
import app.civilight.pro.core.ui.ro

/*
 * 각주: 본문 아래의 목록 · 번호 곁의 풍선(읽기) · 키보드 위 막대의 자리에서 적기.
 * 목록과 풍선은 같은 칸 이름(「각주:id」)을 써서 한 곳에서 보이게 한 가린 글이 다른 곳에서도 보인다.
 */

/** 각주의 차례: 글에 나오는 순서. 글에 없는 것은 끝에. */
internal fun notesInOrder(p: WikiPage, numbers: Map<String, Int>) = p.footnotes.sortedBy { numbers[it.id] ?: Int.MAX_VALUE }

private const val ReadField = "각주:"

/** 각주의 글(읽기만). 비었으면 「내용 없음」. 속의 링크와 가린 글이 먼저 눌린다. */
@Composable
private fun NoteWords(id: String, body: String, desk: PageDesk, ctx: RichCtx, modifier: Modifier = Modifier) =
    RichField(ReadField + id, body.trim(), "각주 내용", ctx, desk.ed, 0, null, Cv.type.direction, desk.env.onSpot, modifier, hint = "내용 없음", keepHint = true)

/** 번호. 본문에 없는 각주는 「–」. */
@Composable
private fun NoteNumber(n: Int?, modifier: Modifier = Modifier) = Text(
    n?.toString() ?: "–", modifier.widthIn(min = 20.dp), style = Cv.type.direction.copy(fontWeight = FontWeight.SemiBold), color = if (n == null) Cv.colors.sub else Cv.colors.link, maxLines = 1,
)

/** 본문 아래의 각주 목록. 왼쪽 48(번호)은 본문의 그 번호로, 나머지(글)는 바로 적기로. */
internal fun LazyListScope.footnotes(desk: PageDesk, p: WikiPage, numbers: Map<String, Int>, ctx: RichCtx, gap: Dp, edit: Boolean) {
    if (p.footnotes.isEmpty()) return
    item("~각주") { Section("각주", Modifier.animateItem().padding(top = gap)) }
    for (f in notesInOrder(p, numbers)) item("$ReadField${f.id}") {
        val n = numbers[f.id]
        Row(Modifier.animateItem().fillMaxWidth().bleed(20.dp, 12.dp)) {
            Box(
                Modifier.heightIn(min = 48.dp)
                    .then(if (n != null) Modifier.tap(RowShape, { desk.seekNote(f.id) }).semantics { contentDescription = "본문의 ${"각주 $n".ro()} 이동" } else Modifier)
                    .padding(start = 20.dp, top = 12.dp, end = 8.dp, bottom = 12.dp),
            ) { NoteNumber(n, if (n != null) Modifier.clearAndSetSemantics {} else Modifier.semantics { contentDescription = "번호 없음" }) }
            // 두 자리는 4만큼 겹친다: 글은 번호에서 12 떨어지고, 누르는 면은 글의 왼쪽으로 8.
            Column(
                Modifier.weight(1f).bleed(4.dp, 0.dp).fillMaxWidth().heightIn(min = 48.dp)
                    .then(if (edit) Modifier.tap(RowShape, { desk.writeNote(f.id) }, label = "각주 편집") else Modifier)
                    .padding(start = 8.dp, top = 12.dp, end = 12.dp, bottom = 12.dp),
            ) {
                NoteWords(f.id, f.body, desk, ctx)
                if (n == null) Text("본문에 없음", style = Cv.type.caption, color = Cv.colors.sub)
            }
        }
    }
}

/** 번호 곁의 풍선. 읽는 단계는 이것 하나다: 제목도 버튼도 없고, 글을 누르면 그대로 적기로 바뀐다. */
@Composable
internal fun NoteBalloon(desk: PageDesk, state: BalloonState, p: WikiPage, numbers: Map<String, Int>, ctx: RichCtx, edit: Boolean) {
    val ed = desk.ed
    val now = ed.reading
    // 다른 번호로 옮겨 갈 때 새 자리를 알게 되는 한 틀 동안은 앞의 자리에 머문다.
    val before = remember { arrayOfNulls<Rect>(1) }
    val seat = if (now == null) null else ed.seatOf(now) ?: before[0]
    SideEffect { before[0] = seat }
    // 물러나는 동안에는 마지막에 보이던 글 그대로.
    val last = remember { arrayOf<Triple<String, Int?, String>?>(null) }
    if (now != null) last[0] = Triple(now.id, numbers[now.id], p.footnotes.firstOrNull { it.id == now.id }?.body.orEmpty())
    val (id, n, body) = last[0] ?: return
    CvBalloon(state, seat, { ed.reading = null }, "각주 ${n ?: ""}".trim(), if (edit && now != null) ({ desk.writeNote(id) }) else null, "각주 편집") {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(BalloonGap)) {
            NoteNumber(n)
            NoteWords(id, body, desk, ctx, Modifier.weight(1f))
        }
    }
}

/**
 * 각주 적기: 키보드 위 막대가 있던 그 자리. 한 줄 64에서 네 줄까지 위로 자라고 그다음은 안에서 넘긴다.
 * 삭제와 완료는 마지막 줄에 맞춘다. [band] = 본문과 같은 좌우 끝선. 막 넣은 각주에는 삭제가 없다(비워 두고 닫으면 저절로 사라진다).
 */
@Composable
internal fun NoteBar(now: NoteEdit, desk: PageDesk, p: WikiPage, numbers: Map<String, Int>, ctx: RichCtx, band: Modifier) {
    val ed = desk.ed
    val overlay = LocalOverlay.current
    val seen = remember(now) { arrayOf(numbers[now.id]) }
    numbers[now.id]?.let { seen[0] = it }
    val acts = remember(desk, now.id) {
        object : FieldActs {
            override fun write(text: String) = desk.saveNote(now.id, text)
            override val lines get() = true
        }
    }
    // 위에 뜬 창(삭제 확인 · 새 페이지)을 그냥 닫으면 적던 자리로 돌아온다.
    LaunchedEffect(overlay.open) { if (!overlay.open && ed.active == null && ed.want == null && ed.noting === now) ed.focus(now.field) }
    val line = with(LocalDensity.current) { Cv.type.direction.lineHeight.toDp() }
    Row(
        Modifier.fillMaxWidth().onGloballyPositioned { ed.noteAt = it.boundsInWindow() }.paperBottom().onSizeChanged { ed.noteTall = it.height }.then(band).padding(vertical = 8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        if (!now.fresh) IconBtn(Ic.Trash, "각주 삭제", { desk.deleteNote(now.id) }, Modifier.bleed(16.dp, 0.dp), tint = Cv.colors.danger, size = 20.dp)
        NoteNumber(seen[0], Modifier.align(Alignment.Top).padding(top = 12.dp).semantics { contentDescription = seen[0]?.let { "각주 $it" } ?: "본문에 없는 각주" })
        Box(Modifier.weight(1f).padding(start = 12.dp, top = 12.dp, bottom = 12.dp).heightIn(max = line * 4).verticalScroll(rememberScrollState())) {
            RichField(
                now.field, p.footnotes.firstOrNull { it.id == now.id }?.body.orEmpty(), "각주 내용", ctx, ed, desk.draft.rewound, acts, Cv.type.direction, desk.env.onSpot,
                Modifier.fillMaxWidth(), hint = "각주 내용",
            )
        }
        QuietButton("완료", { desk.closeNote() }, edge = EdgeAlign.End, strong = true)
    }
}
