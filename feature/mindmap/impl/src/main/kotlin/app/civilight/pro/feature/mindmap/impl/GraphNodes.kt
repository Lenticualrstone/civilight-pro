package app.civilight.pro.feature.mindmap.impl

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextLayoutResult
import kotlin.math.abs

/** 스프링 하나: 감쇠 · 세기. */
internal class Give(val damp: Float, val stiff: Float)
internal val MOVE = Give(0.9f, 700f)
/** 자동 정렬 · 되돌리기: 여러 장이 함께 천천히. */
internal val TIDY = Give(0.9f, 150f)
/** 놓은 카드: 던진 속도로 조금 지나쳤다가 앉는다. */
internal val DROP = Give(0.8f, 420f)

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

/** 판 위의 선 하나와 그 움직임(모두 0–1). */
internal class LineNode(var line: Line, var a: CardNode, var b: CardNode) {
    val curve = Curve()
    var bend = 0f; var at = 0.5f
    var route = Route(0f, 0.5f)
    /** 강조 · 가운데에서 갈라짐 · 그어짐 · 양 끝의 화살촉. */
    var hot = 0f; var cut = 0f; var grow = 1f
    var headA = if (line.toA && !line.toB) 1f else 0f; var headB = if (line.toB && !line.toA) 1f else 0f
    /** 미리 그은 선을 거두는 중. */
    var cutting = false
    /** 미리 그은 선이 b에서 a로 자라는지. */
    var fromB = false
    var name: TextLayoutResult? = null
    /** 고른 동안의 굵은 이름. */
    var strong: (() -> TextLayoutResult)? = null
    /** 이름의 폭(dp, 좌우 8씩 포함). 이름이 없으면 0. */
    var nameW = 0f; var nameH = LABEL_HH * 2
    var lane = line.lane
    /** 아직 길을 찾지 않았거나, 이름 · 벌린 폭이 바뀌어 다시 찾아야 함. */
    var fresh = true

    fun shape(): Curve = curve.apply { set(a.x, a.y, a.hw, a.hh, b.x, b.y, b.hw, b.hh, bend) }
    fun joins(p: String, q: String) = line.a == p && line.b == q || line.a == q && line.b == p
}

/** 잇는 중의 점선. 끝([x], [y])은 손가락이나 붙은 카드의 테두리. */
internal class Pull(val from: CardNode) {
    var x = from.x; var y = from.y
    var to: CardNode? = null
    /** 카드로 되감겨 들어가는 중. */
    var back = false
    val glue = Glue()
}

/** 붙음: 목표가 바뀌는 순간의 차이만 부드럽게 줄이고, 그 밖에는 손가락과 1:1. */
internal class Glue {
    private var key: Any? = null
    private var lastX = 0f; private var lastY = 0f
    private var restX = 0f; private var restY = 0f
    fun start(x: Float, y: Float) { key = null; lastX = x; lastY = y; restX = 0f; restY = 0f }
    fun aim(x: Float, y: Float, k: Any?) { if (k != key) { restX += lastX - x; restY += lastY - y; key = k }; lastX = x; lastY = y }
    val x get() = lastX + restX
    val y get() = lastY + restY
    fun step(k: Float): Boolean { restX *= 1 - k; restY *= 1 - k; if (abs(restX) + abs(restY) < 0.05f) { restX = 0f; restY = 0f }; return restX != 0f || restY != 0f }
    fun drop() { restX = 0f; restY = 0f }
}
