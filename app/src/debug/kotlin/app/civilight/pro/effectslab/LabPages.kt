package app.civilight.pro.effectslab

import android.graphics.Bitmap
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.civilight.pro.core.effects.backdrop.BackdropMode
import app.civilight.pro.core.effects.backdrop.FrostStrength
import app.civilight.pro.core.effects.backdrop.backdropBehind
import app.civilight.pro.core.effects.backdrop.backdropScrim
import app.civilight.pro.core.effects.backdrop.frostSource
import app.civilight.pro.core.effects.backdrop.frostedPanel
import app.civilight.pro.core.effects.backdrop.rememberFrostCapture
import app.civilight.pro.core.effects.backdrop.withFrostHalo
import app.civilight.pro.core.effects.card.DevelopFrameStage
import app.civilight.pro.core.effects.card.rememberDevelopFrameState
import app.civilight.pro.core.effects.hourglass.HourglassStage
import app.civilight.pro.core.effects.input.rememberDeviceTilt
import app.civilight.pro.core.effects.ribbon.GoldRibbonStage
import app.civilight.pro.core.effects.ribbon.rememberGoldRibbonState
import app.civilight.pro.core.effects.liquid.ClueMoment
import app.civilight.pro.core.effects.hourglass.HourglassColors
import app.civilight.pro.core.effects.hourglass.HourglassSlot
import app.civilight.pro.core.effects.melt.HomeOpenMelt
import app.civilight.pro.core.effects.melt.HomeOpenSnapshot
import app.civilight.pro.core.effects.melt.HomeStage
import app.civilight.pro.core.effects.melt.HomeStageView
import app.civilight.pro.core.effects.melt.rememberHomeOpenMeltState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import app.civilight.pro.core.effects.seal.WaxSeal
import app.civilight.pro.core.effects.seal.rememberWaxSealState
import app.civilight.pro.core.effects.liquid.LinkMoment
import app.civilight.pro.core.effects.liquid.LinkThickness
import app.civilight.pro.core.effects.liquid.LiquidTransition
import app.civilight.pro.core.effects.liquid.LiquidTransitionKind
import app.civilight.pro.core.effects.liquid.SaveMoment
import app.civilight.pro.core.effects.liquid.SolveMoment
import app.civilight.pro.core.effects.liquid.SplashMoment
import app.civilight.pro.core.effects.liquid.rememberClueMoment
import app.civilight.pro.core.effects.liquid.rememberLinkMoment
import app.civilight.pro.core.effects.liquid.rememberLiquidTransitionState
import app.civilight.pro.core.effects.liquid.rememberSaveMoment
import app.civilight.pro.core.effects.liquid.rememberSolveMoment
import app.civilight.pro.core.effects.liquid.rememberSplashMoment

/** 시험용 표지 그림(코드로 그림 — 참고 이미지는 앱에 넣지 않음). */
private fun testCover(): Bitmap {
    val w = 640; val h = 960
    val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(b)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), intArrayOf(0xFF1B2A4A.toInt(), 0xFF6B4A7A.toInt(), 0xFFE0A070.toInt()), null, Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
    p.shader = RadialGradient(w * .5f, h * .62f, w * .22f, intArrayOf(0xFFFFF0C0.toInt(), 0x00FFF0C0), null, Shader.TileMode.CLAMP)
    c.drawCircle(w * .5f, h * .62f, w * .22f, p)
    p.shader = null; p.color = 0xFF0E1420.toInt()
    val path = android.graphics.Path().apply { moveTo(0f, h * .78f); lineTo(w * .3f, h * .66f); lineTo(w * .55f, h * .74f); lineTo(w * .8f, h * .6f); lineTo(w.toFloat(), h * .7f); lineTo(w.toFloat(), h.toFloat()); lineTo(0f, h.toFloat()); close() }
    c.drawPath(path, p)
    return b
}

@Composable
internal fun CardPage() {
    var lit by rememberSaveable { mutableStateOf(true) }
    var rm by rememberSaveable { mutableStateOf(false) }
    var withCover by rememberSaveable { mutableStateOf(true) }
    var mixOn by rememberSaveable { mutableStateOf(false) }
    val mix by animateFloatAsState(if (mixOn) 1f else 0f, tween(900), label = "mix")
    val cover = remember { testCover().asImageBitmap() }
    val st = rememberDevelopFrameState()
    Box(Modifier.fillMaxSize()) {
        DevelopFrameStage(Modifier.fillMaxSize().clickable { st.press() }, cover = if (withCover) cover else null,
            quality = LabState.quality.value, lit = lit, reducedMotion = rm, state = st,
            coverNext = if (withCover) null else cover, coverMix = if (withCover) 0f else mix)
        Box(Modifier.align(Alignment.BottomStart)) {
            Controls {
                Chip(if (withCover) "표지 그림" else "아이콘 각인") { withCover = !withCover }
                if (!withCover) Chip("다음 그림으로 넘기기") { mixOn = !mixOn }
                Chip(if (lit) "빛 켜짐" else "끝 칸(빈 아크릴)") { lit = !lit }
                Chip(if (rm) "동작 줄이기 켜짐" else "동작 줄이기") { rm = !rm }
                Chip("누름 반응") { st.press() }
            }
        }
    }
}

@Composable
internal fun RibbonPage() {
    var rm by rememberSaveable { mutableStateOf(false) }
    val st = rememberGoldRibbonState()
    Box(Modifier.fillMaxSize()) {
        GoldRibbonStage(Modifier.fillMaxSize().clickable { st.windIn() }, quality = LabState.quality.value, reducedMotion = rm, state = st)
        Box(Modifier.align(Alignment.BottomStart)) {
            Controls {
                Chip("감기 다시") { st.windIn() }
                Chip(if (rm) "동작 줄이기 켜짐" else "동작 줄이기") { rm = !rm }
            }
        }
    }
}

@Composable
internal fun TiltPage() {
    var on by rememberSaveable { mutableStateOf(true) }
    val tilt by rememberDeviceTilt(on)
    Box(Modifier.fillMaxSize()) {
        HourglassStage(Modifier.fillMaxSize(), tilt = tilt, quality = LabState.quality.value)
        Column(Modifier.align(Alignment.BottomStart)) {
            Text("기울기 x %.2f · y %.2f".format(tilt.x, tilt.y), color = Color.White, fontSize = 14.sp, modifier = Modifier.padding(start = 12.dp))
            Controls { Chip(if (on) "기울기 켜짐" else "기울기 꺼짐") { on = !on } }
        }
    }
}

@Composable
internal fun BackdropPage() {
    var mode by rememberSaveable { mutableStateOf(BackdropMode.DimOnly) }
    var strength by rememberSaveable { mutableStateOf(FrostStrength.Medium) }
    var open by rememberSaveable { mutableStateOf(true) }
    val p by animateFloatAsState(if (open) 1f else 0f, tween(if (open) 200 else 150), label = "p")
    val capture = rememberFrostCapture()
    val paper = Color(0xFFF3EFE7)
    Box(Modifier.fillMaxSize()) {
        // 뒤 화면 — 글 · 색 조각이 있는 목록
        Column(Modifier.fillMaxSize().frostSource(capture).backdropBehind(mode, p).padding(top = 48.dp, start = 16.dp, end = 16.dp)) {
            repeat(14) { i ->
                Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(44.dp).clip(RoundedCornerShape(8.dp))
                    .background(listOf(Color(0xFF2A2A2E), Color(0xFF6C46C4), Color(0xFFA08F7C), Color(0xFF8B1E2B))[i % 4])) {
                    Text("뒤 화면 줄 ${i + 1} — 「유리등 항로」 조사 수첩", color = Color.White, fontSize = 14.sp, modifier = Modifier.padding(12.dp))
                }
            }
        }
        Box(Modifier.fillMaxSize().backdropScrim(mode, p))
        if (p > 0f) {
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 180.dp, start = 16.dp, end = 16.dp)
                .clip(RoundedCornerShape(20.dp)).frostedPanel(mode, strength, paper, capture).padding(20.dp)) {
                val st = TextStyle(color = Color(0xFF1A1A1A), fontSize = 16.sp)
                Text("「유리등 항로」를 보관할까요?", style = if (mode == BackdropMode.Frosted) st.withFrostHalo(paper) else st)
                Text("보관한 프로젝트는 「보관」 탭에서 다시 꺼낼 수 있어요.", style = (if (mode == BackdropMode.Frosted) st.withFrostHalo(paper) else st).copy(fontSize = 13.sp))
            }
        }
        Box(Modifier.align(Alignment.BottomStart)) {
            Controls {
                Chip("모드: " + when (mode) { BackdropMode.DimOnly -> "어둡게만"; BackdropMode.Blur -> "배경 블러"; BackdropMode.Frosted -> "서리유리" }) {
                    mode = BackdropMode.entries[(mode.ordinal + 1) % BackdropMode.entries.size]
                }
                Chip("서리유리 세기: " + when (strength) { FrostStrength.Strong -> "강하게"; FrostStrength.Medium -> "적당히"; FrostStrength.Weak -> "약하게" }) {
                    strength = FrostStrength.entries[(strength.ordinal + 1) % 3]
                }
                Chip(if (open) "닫기" else "열기") { open = !open }
            }
        }
    }
}

@Composable
internal fun MomentsPage() {
    val paper = Color(0xFFF3EFE7)
    var dark by rememberSaveable { mutableStateOf(false) }
    var thick by rememberSaveable { mutableStateOf(LinkThickness.Normal) }
    var rm by rememberSaveable { mutableStateOf(false) }
    val save = rememberSaveMoment(); val solve = rememberSolveMoment(); val link = rememberLinkMoment(); val clue = rememberClueMoment()
    val dens = androidx.compose.ui.platform.LocalDensity.current.density
    val bg = if (dark) Color(0xFF111111) else paper
    val fg = if (dark) Color(0xFFEDEAE4) else Color(0xFF1A1A1A)
    Box(Modifier.fillMaxSize().background(bg)) {
        // 저장: 장 제목과 밑선(100dp 위치)
        Text(if (save.done) "제3장 · 저장됨" else "제3장 · 고치는 중", color = fg, fontSize = 18.sp, modifier = Modifier.padding(start = 24.dp, top = 80.dp))
        val line = androidx.compose.ui.geometry.Rect(24 * dens, 116 * dens, 260 * dens, 118 * dens)
        // 해결 · 연결: 노드 둘
        Box(Modifier.padding(start = 24.dp, top = 200.dp).size(90.dp, 40.dp).clip(RoundedCornerShape(10.dp)).background(fg.copy(alpha = .1f))) { Text("하늬", color = fg, modifier = Modifier.align(Alignment.Center)) }
        Box(Modifier.padding(start = 220.dp, top = 280.dp).size(90.dp, 40.dp).clip(RoundedCornerShape(10.dp)).background(fg.copy(alpha = .1f))) { Text("스승", color = fg, modifier = Modifier.align(Alignment.Center)) }
        val a = androidx.compose.ui.geometry.Offset(114 * dens, 220 * dens); val b = androidx.compose.ui.geometry.Offset(220 * dens, 300 * dens)
        // 새 단서: 줄 끝 표식
        Text("조사 수첩 · 새 단서 「등대 일지」" + if (clue.done) "  ✦" else "", color = fg, fontSize = 15.sp, modifier = Modifier.padding(start = 24.dp, top = 400.dp))
        val badge = androidx.compose.ui.geometry.Offset(320 * dens, 410 * dens)
        SaveMoment(line, Modifier.fillMaxSize(), save, dark, LabState.quality.value, rm)
        SolveMoment(a, b, Modifier.fillMaxSize(), solve, thick, dark, LabState.quality.value, rm)
        LinkMoment(a, b, Modifier.fillMaxSize(), link, thick, dark, LabState.quality.value, rm)
        ClueMoment(badge, Modifier.fillMaxSize(), clue, dark, LabState.quality.value, rm)
        Box(Modifier.align(Alignment.BottomStart)) {
            Controls {
                Chip("저장") { save.play() }
                Chip("사건 해결") { solve.play() }
                Chip("연결 성공") { link.play() }
                Chip("새 단서") { clue.play() }
                Chip("굵기: " + thick.name) { thick = LinkThickness.entries[(thick.ordinal + 1) % 3] }
                Chip(if (dark) "다크" else "라이트") { dark = !dark }
                Chip(if (rm) "동작 줄이기 켜짐" else "동작 줄이기") { rm = !rm }
            }
        }
    }
}

@Composable
internal fun SplashPage() {
    var rm by rememberSaveable { mutableStateOf(false) }
    val st = rememberSplashMoment()
    androidx.compose.runtime.LaunchedEffect(Unit) { st.play() }
    Box(Modifier.fillMaxSize().background(Color(0xFF111111))) {
        SplashMoment(Modifier.fillMaxSize(), st, dark = true, quality = LabState.quality.value, reducedMotion = rm)
        Box(Modifier.align(Alignment.BottomStart)) {
            Controls {
                Chip("다시 재생") { st.play() }
                Chip(if (rm) "동작 줄이기 켜짐" else "동작 줄이기") { rm = !rm }
            }
        }
    }
}

@Composable
internal fun TransitionsPage() {
    var kind by rememberSaveable { mutableStateOf(LiquidTransitionKind.PageWave) }
    var rm by rememberSaveable { mutableStateOf(false) }
    val st = rememberLiquidTransitionState()
    LiquidTransition(st, kind, Modifier.fillMaxSize(), dark = false, quality = LabState.quality.value, reducedMotion = rm,
        outgoing = { FakeScreen("원고 · 제3장", Color(0xFFF3EFE7), Color(0xFF1A1A1A)) },
        incoming = { FakeScreen("원고 · 제4장", Color(0xFFE6E0D4), Color(0xFF3A2A1A)) })
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.align(Alignment.BottomStart)) {
            Controls {
                Chip("종류: " + when (kind) { LiquidTransitionKind.PageWave -> "장 넘기기 물결"; LiquidTransitionKind.BlackSun -> "검은 태양"; LiquidTransitionKind.MercuryVeil -> "수은 막" }) {
                    kind = LiquidTransitionKind.entries[(kind.ordinal + 1) % 3]
                }
                Chip("앞으로") { st.forward() }
                Chip("뒤로") { st.back() }
                Chip(if (rm) "동작 줄이기 켜짐" else "동작 줄이기") { rm = !rm }
            }
        }
    }
}

@Composable
private fun FakeScreen(title: String, bg: Color, fg: Color) {
    Column(Modifier.fillMaxSize().background(bg).padding(top = 64.dp, start = 24.dp, end = 24.dp)) {
        Text(title, color = fg, fontSize = 22.sp)
        repeat(12) { Text("그날 밤 유리등은 세 번 깜빡였다. 하늬는 항로표를 접어 품에 넣었다. ($it)", color = fg.copy(alpha = .8f), fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp)) }
    }
}

@Composable
internal fun SealPage() {
    var rm by rememberSaveable { mutableStateOf(false) }
    val st = rememberWaxSealState(locked = true)
    Box(Modifier.fillMaxSize().background(Color(0xFFF3EFE7))) {
        WaxSeal(Modifier.fillMaxWidth().height(420.dp).padding(top = 48.dp), st, Color(0xFFF3EFE7), LabState.quality.value, rm)
        Box(Modifier.align(Alignment.BottomStart)) {
            Controls {
                Chip("잠그기(1500ms)") { st.lock() }
                Chip("풀기(1100ms)") { st.unlock() }
                Chip(if (rm) "동작 줄이기 켜짐" else "동작 줄이기") { rm = !rm }
            }
        }
    }
}

@Composable
internal fun MeltPage() {
    var view by rememberSaveable { mutableStateOf(HomeStageView.Hourglass) }
    var onOverview by rememberSaveable { mutableStateOf(false) }
    var focusOn by rememberSaveable { mutableStateOf(false) }
    var inset by rememberSaveable { mutableStateOf(false) }
    var rect by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    val melt = rememberHomeOpenMeltState()
    val cover = remember { testCover().asImageBitmap() }
    val snap = HomeOpenSnapshot(view, HourglassColors.Default, cover = cover, stage = if (inset) rect else null)
    Box(Modifier.fillMaxSize()) {
        if (onOverview) FakeScreen("개요 · 유리등 항로", Color(0xFFF3EFE7), Color(0xFF1A1A1A))
        else Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f }) {
            HomeStage(view, (if (inset) Modifier.padding(start = 48.dp, end = 48.dp, top = 140.dp, bottom = 320.dp) else Modifier).fillMaxSize()
                .onGloballyPositioned { rect = it.boundsInRoot() }, quality = LabState.quality.value, cover = cover, focus = if (focusOn) HourglassSlot.Liquid else null)
            Text("유리등 항로", color = Color.White.copy(alpha = melt.uiAlpha), fontSize = 22.sp, modifier = Modifier.align(Alignment.TopCenter).padding(top = 72.dp))
        }
        HomeOpenMelt(melt, Modifier.fillMaxSize(), LabState.quality.value, onCovered = { onOverview = !melt.isClosing }, onFinished = {})
        Box(Modifier.align(Alignment.BottomStart)) {
            Controls {
                Chip("보기: " + if (view == HomeStageView.Hourglass) "모래시계" else "현상 액자") { view = if (view == HomeStageView.Hourglass) HomeStageView.Frame else HomeStageView.Hourglass }
                Chip("열기(1800ms)") { if (melt.running) melt.hurry() else if (!onOverview) melt.open(snap) }
                Chip("돌아오기(1500ms)") { if (onOverview) melt.close(snap) }
                Chip(if (focusOn) "칸 강조 켜짐(액체)" else "칸 강조") { focusOn = !focusOn }
                Chip(if (inset) "무대 사각형 켜짐" else "무대 사각형") { inset = !inset }
            }
        }
    }
}
