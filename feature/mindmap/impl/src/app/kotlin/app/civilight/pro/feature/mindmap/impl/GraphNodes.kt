package app.civilight.pro.feature.mindmap.impl

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
    /** 저장된 자리. */
    var toX = info.x; var toY = info.y

    /** 손가락이 끄는 중(그림자). */
    var held by mutableStateOf(false)
    /** 또렷함: 다른 카드를 고르면 옅어진다. */
    var dim by mutableFloatStateOf(1f)
    var pressed by mutableStateOf(false)
    /** 마지막에 집은 것이 맨 위. */
    var z by mutableIntStateOf(0)

    /** 길을 찾을 때의 자리: 끄는 중이면 손가락 아래, 아니면 저장된 자리. */
    fun spot() = if (held) CardBox(x, y, hw, hh) else CardBox(toX, toY, hw, hh)
    fun now() = CardBox(x, y, hw, hh)
    fun place(x: Float, y: Float) { this.x = x; this.y = y; toX = x; toY = y }
}

/** 재어 둔 관계 이름(크기는 px). 화면 밖의 시험에서는 글 없이 크기만 있다. */
internal class Label(val w: Int, val h: Int, val text: TextLayoutResult?) { constructor(text: TextLayoutResult) : this(text.size.width, text.size.height, text) }

/** 판 위의 선 하나. */
internal class LineNode(var line: Line, var a: CardNode, var b: CardNode) {
    val curve = Curve()
    /** 지금 그려진 휨과 이름의 자리. 카드를 끄는 동안에만 [route]를 뒤따른다. */
    var bend = Float.NaN; var at = 0.5f
    var route = Route(0f, 0.5f)
    /** 또렷함: 고른 카드와 상관없는 선은 옅어진다. */
    var dim = 1f
    /** 양 끝의 화살촉. */
    val headA get() = line.toA && !line.mutual
    val headB get() = line.toB && !line.mutual
    var name: TextLayoutResult? = null
    /** 고른 동안의 굵은 이름. */
    var strong: (() -> TextLayoutResult?)? = null
    /** 이름의 폭(dp, 좌우 8씩 포함). 이름이 없으면 0. */
    var nameW = 0f; var nameH = LABEL_HH * 2
    var lane = line.lane
    /** 아직 길을 찾지 않았거나, 이름 · 벌린 폭이 바뀌어 다시 찾아야 함. */
    var fresh = true

    /** 찾은 길에 바로 앉힌다. */
    fun rest() { bend = route.bend; at = route.at }
    fun shape(): Curve = curve.apply { set(a.x, a.y, a.hw, a.hh, b.x, b.y, b.hw, b.hh, bend) }
    fun joins(p: String, q: String) = line.a == p && line.b == q || line.a == q && line.b == p
}
