package app.civilight.pro.feature.mindmap.impl

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextLayoutResult

/** 판 위의 카드 한 장. 자리는 그리는 단계에서만 읽으므로 끌어도 화면을 다시 짜지 않는다. 단위는 dp. */
@Stable
internal class CardNode(info: CardInfo) {
    val id = info.id
    var info by mutableStateOf(info)
    /** 지금 그려진 가운데. */
    var x by mutableFloatStateOf(info.x)
    var y by mutableFloatStateOf(info.y)
    var hw by mutableFloatStateOf(65f)
    var hh by mutableFloatStateOf(CARD_H / 2)
    /** 저장된 자리(가고 있는 곳). */
    var toX = info.x; var toY = info.y
    var vx = 0f; var vy = 0f
    var give = MOVE

    /** 손가락이 끄는 중. */
    var held by mutableStateOf(false)
    /** 들린 정도(그림자 · 크기), 나타난 정도. */
    var up by mutableFloatStateOf(0f)
    var seen by mutableFloatStateOf(1f)
    /** 또렷함: 다른 카드를 고르면 옅어진다. */
    var dim by mutableFloatStateOf(1f)
    var pressed by mutableStateOf(false)
    /** 마지막에 집은 것이 맨 위. */
    var z by mutableIntStateOf(0)
    /** 내려앉을 때마다 1씩: 테두리 빛. */
    var landed by mutableIntStateOf(0)
    var landAt: Offset? = null
    var landPower = 1f

    /** 길을 찾을 때의 자리: 끄는 중이면 손가락 아래, 아니면 갈 곳. */
    fun spot() = if (held) CardBox(x, y, hw, hh) else CardBox(toX, toY, hw, hh)
    fun now() = CardBox(x, y, hw, hh)
}

/** 재어 둔 관계 이름(크기는 px). 화면 밖의 시험에서는 글 없이 크기만 있다. */
internal class Label(val w: Int, val h: Int, val text: TextLayoutResult?) { constructor(text: TextLayoutResult) : this(text.size.width, text.size.height, text) }

/** 판 위의 선 하나와 그 움직임(모두 0–1). */
internal class LineNode(var line: Line, var a: CardNode, var b: CardNode) {
    val curve = Curve()
    var bend = 0f; var at = 0.5f
    var route = Route(0f, 0.5f)
    /** 강조 · 가운데에서 갈라짐 · 그어짐 · 양 끝의 화살촉. */
    var hot = 0f; var cut = 0f; var grow = 1f
    /** 또렷함: 고른 카드와 상관없는 선은 옅어진다. */
    var dim = 1f
    var headA = if (line.toA && !line.toB) 1f else 0f; var headB = if (line.toB && !line.toA) 1f else 0f
    /** 미리 그은 선을 거두는 중. */
    var cutting = false
    /** 미리 그은 선이 b에서 a로 자라는지. */
    var fromB = false
    var name: TextLayoutResult? = null
    /** 고른 동안의 굵은 이름. */
    var strong: (() -> TextLayoutResult?)? = null
    /** 이름의 폭(dp, 좌우 8씩 포함). 이름이 없으면 0. */
    var nameW = 0f; var nameH = LABEL_HH * 2
    var lane = line.lane
    /** 아직 길을 찾지 않았거나, 이름 · 벌린 폭이 바뀌어 다시 찾아야 함. */
    var fresh = true

    fun shape(): Curve = curve.apply { set(a.x, a.y, a.hw, a.hh, b.x, b.y, b.hw, b.hh, bend) }
    fun joins(p: String, q: String) = line.a == p && line.b == q || line.a == q && line.b == p
}
