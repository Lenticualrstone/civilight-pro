package app.civilight.pro.weblink

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.link.LinkFail
import kotlin.math.ceil

/**
 * 판과 막대의 크기(픽셀). 시안의 값(판 240 · 확인 296 · 자세히 312 · 막대 64)이 바닥이고, 기기 글자를 키우면 글이 들어가는 만큼만 커진다.
 * 판의 높이는 모든 단계의 글 가운데 가장 긴 것으로 정한다 — 단계가 바뀔 때 버튼이 움직이지 않게.
 * 확인 판만 스위치 줄의 높이만큼 위로 더 높다(버튼은 그 자리).
 */
@Immutable
internal data class PlateSizes(
    val panelW: Float, val panelH: Float, val askH: Float, val moreH: Float, val barW: Float, val barH: Float, val barBottom: Float,
    val buttonH: Float, val barButtonW: Float, val barButtonH: Float, val discInBar: Float,
    /** 종이에서 판이 쓸 수 있는 높이. */
    val roomH: Float,
    /** 글자를 크게 쓰는 기기: 한 줄로 자르던 글을 두 줄까지. */
    val big: Boolean,
    val whoStyle: TextStyle,
    /** 글 아래로 비울 높이(버튼과 여백). */
    val footDp: Dp, val barButtonDp: Dp, val barHeightDp: Dp, val barBottomDp: Dp,
) {
    /** 판의 높이. 종이보다 크지 않게. */
    fun panelHeight(stage: LinkStage): Float = (if (stage == LinkStage.More) moreH else if (stage == LinkStage.Ask) askH else panelH).coerceAtMost(roomH)
}

/** 자세히의 한 줄 위아래. 글이 두 줄이 되어도 옆 줄과 붙지 않게. */
internal val ROW_GAP = 6.dp

/** 확인 판의 설명이 차지하는 가장 낮은 높이. 설명이 한 줄이어도 스위치가 같은 자리에 온다. */
internal val NOTE_MIN = 48.dp

/** 어느 단계의 글이든 이 안에 있다. 이름(브라우저)은 한 줄로 자르므로 길이를 재지 않는다. */
private val AllWords: List<LinkWords> by lazy {
    buildList {
        for (s in listOf(LinkStage.Address, LinkStage.Fetching, LinkStage.Find, LinkStage.Ask, LinkStage.Join)) add(wordsOf(s))
        add(wordsOf(LinkStage.Ask, first = true))
        add(wordsOf(LinkStage.Find, kept = true))
        add(wordsOf(LinkStage.Failed, fail = LinkFail.NotFound, kept = true))
        LinkFail.entries.forEach { add(wordsOf(LinkStage.Failed, fail = it)) }
        NoScannerWhy.entries.forEach { add(wordsOf(LinkStage.NoScanner, noScanner = it)) }
    }
}

/** [inScript] = 원고 화면. 막대가 입력 막대의 자리(높이 116, 낮은 창 64)에 그 폭으로 앉는다. */
@Composable
internal fun rememberPlateSizes(paper: IntSize, inScript: Boolean): PlateSizes {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer(64)
    val t = Cv.type
    val frame = Cv.frame
    val who = remember(t) { t.caption.copy(fontSize = 14.sp, lineHeight = 20.sp) }
    val item = t.item; val strong = t.strong; val heading = t.heading; val note = t.note; val caption = t.caption
    return remember(paper, inScript, density, t, frame.wide, frame.medium, frame.short) {
        with(density) {
            fun lines(text: String, style: TextStyle, width: Float, max: Int = 9) =
                measurer.measure(text, style, maxLines = max, constraints = Constraints(maxWidth = width.toInt().coerceAtLeast(1))).size.height.toFloat()
            fun wide(text: String, style: TextStyle) = ceil(measurer.measure(text, style, maxLines = 1).size.width.toFloat())

            val big = fontScale > 1.15f
            val max = if (big) 2 else 1
            val pw = paper.width.toFloat()
            val panelW = minOf(pw - 16.dp.toPx(), 480.dp.toPx()).coerceAtLeast(0f)
            val inner = panelW - 48.dp.toPx()
            val half = (inner - 8.dp.toPx()) / 2 - 40.dp.toPx()
            val buttonH = maxOf(48.dp.toPx(), AllWords.maxOf { maxOf(lines(it.left, item, half, 2), lines(it.right, strong, half, 2)) } + 16.dp.toPx())
            val head = maxOf(48.dp.toPx(), AllWords.maxOf { lines(it.title, heading, inner - 64.dp.toPx(), 2) + lines(it.who, who, inner - 64.dp.toPx(), max) })
            val body = maxOf(48.dp.toPx(), AllWords.maxOf { lines(it.note, note, inner) })
            val foot = buttonH + 24.dp.toPx() + 16.dp.toPx()
            val panelH = maxOf(240.dp.toPx(), 24.dp.toPx() + head + 16.dp.toPx() + body + foot)

            val askNote = maxOf(NOTE_MIN.toPx(), lines(wordsOf(LinkStage.Ask).note, note, inner), lines(wordsOf(LinkStage.Ask, first = true).note, note, inner))
            val keepText = inner - 56.dp.toPx()
            val keepRow = maxOf(48.dp.toPx(), lines(KEEP, item, keepText) + lines(KEEP_NOTE, caption, keepText) + 8.dp.toPx())
            val askH = maxOf(if (WEB_KEEPS) 296.dp.toPx() else 0f, panelH, 24.dp.toPx() + head + 16.dp.toPx() + askNote + (if (WEB_KEEPS) 16.dp.toPx() + keepRow else 0f) + foot)

            val live = wordsOf(LinkStage.Live)
            fun row(name: String, desc: String, action: String) = (inner - 32.dp.toPx() - wide(action, strong)).let { w -> maxOf(56.dp.toPx(), lines(name, item, w, max) + lines(desc, caption, w, max) + (ROW_GAP * 2).toPx()) }
            val rows = row("연결 방법", "인터넷으로 연결 · 「주변 기기」 권한 없음", "켜기") + row("숨긴 프로젝트", "웹으로 보내는 중", "웹에서 열기")
            val moreH = maxOf(312.dp.toPx(), 24.dp.toPx() + head + 16.dp.toPx() + rows + foot)

            val barW = (if (inScript) minOf(pw - (if (frame.wide) 48.dp else if (frame.medium) 36.dp else 16.dp).toPx() * 2, 680.dp.toPx()) else minOf(pw - 32.dp.toPx(), 480.dp.toPx())).coerceAtLeast(0f)
            val barButtonW = wide(live.right, item) + 41.dp.toPx()
            val barButtonH = maxOf(48.dp.toPx(), lines(live.right, item, barButtonW, 1) + 16.dp.toPx())
            val barText = barW - 8.dp.toPx() - 60.dp.toPx() - barButtonW - 16.dp.toPx()
            val barH = maxOf(64.dp.toPx(), lines(live.title, strong, barText, max) + lines("크롬 · 윈도우 · 여기서는 읽기 전용", caption, barText, max) + 16.dp.toPx(), barButtonH + 16.dp.toPx())
            val slot = if (frame.short) 64.dp.toPx() else 116.dp.toPx()
            val barBottom = if (inScript) maxOf(8.dp.toPx(), (slot - barH) / 2) else 16.dp.toPx()
            PlateSizes(
                panelW, panelH, askH, moreH, barW, barH, barBottom, buttonH, barButtonW, barButtonH, (barH - 48.dp.toPx()) / 2, paper.height - 16.dp.toPx(), big, who,
                foot.toDp(), barButtonW.toDp(), barH.toDp(), barBottom.toDp(),
            )
        }
    }
}
