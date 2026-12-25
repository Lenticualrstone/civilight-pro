package app.civilight.pro.lightlab

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.CivilightTheme
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.effects.light.LightDebug
import app.civilight.pro.core.effects.light.LightPalette
import app.civilight.pro.core.effects.light.LinkGlow
import app.civilight.pro.core.effects.light.LinkLight
import app.civilight.pro.core.effects.light.LocalLightPalette
import app.civilight.pro.core.effects.light.LocalPaperLight
import app.civilight.pro.core.effects.light.PaperLight
import app.civilight.pro.core.effects.light.PaperLightLayer
import app.civilight.pro.core.effects.light.ScrollLight
import app.civilight.pro.core.effects.light.landingLight
import app.civilight.pro.core.effects.light.rememberPaperLight
import app.civilight.pro.core.effects.light.searchLight
import app.civilight.pro.core.plugin.ThemeParser
import kotlinx.coroutines.delay

/**
 * 빛 확인(디버그 전용). 버튼으로 불러 보거나, 순간을 멈춰 찍는다.
 * `--es page home|roll|link|ring --es pal Book|Spectrum|Off --ez dark true --ez plain true --ez calm true --ez bare true`
 * 멈춤: `--ef time 12 --ef way 0.3 --ef roll 1 --ef ring 120`. 혼자 하기: `--es act enter|back|storm|search|land|join`(storm = 잇달아 들어가고 돌아오기).
 */
class LightLabActivity : ComponentActivity() {
    private var request by mutableStateOf(Intent())

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); request = intent }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        request = intent
        val tokens = ThemeParser.parse(assets.open("themes/lilac-raven.theme.json").bufferedReader().readText())
        setContent {
            val ask = request
            fun value(n: String): Float? = if (ask.hasExtra(n)) ask.getFloatExtra(n, 0f) else null
            LaunchedEffect(ask) {
                LightDebug.time = value("time"); LightDebug.way = value("way"); LightDebug.roll = value("roll"); LightDebug.ring = value("ring")
                LightDebug.plain = ask.getBooleanExtra("plain", false); LightDebug.calm = ask.getBooleanExtra("calm", false)
            }
            var dark by remember(ask) { mutableStateOf(ask.getBooleanExtra("dark", false)) }
            var pal by remember(ask) { mutableStateOf(ask.getStringExtra("pal") ?: "Book") }
            CivilightTheme(tokens, dark) {
                CompositionLocalProvider(LocalLightPalette provides LightPalette.entries.find { it.name == pal }) {
                    Lab(ask.getStringExtra("page") ?: "home", ask.getStringExtra("act"), ask.getBooleanExtra("bare", false), ask, { dark = !dark }) {
                        pal = when (pal) { "Book" -> "Spectrum"; "Spectrum" -> "Off"; else -> "Book" }
                    }
                }
            }
        }
    }
}

@Composable
private fun Lab(first: String, act: String?, bare: Boolean, ask: Any, onDark: () -> Unit, onColor: () -> Unit) {
    val light = rememberPaperLight()
    val wide = Cv.frame.wide
    var page by remember(ask) { mutableStateOf(first) }
    val paper = RoundedCornerShape(if (wide) 20.dp else 0.dp)
    LaunchedEffect(page) { if (page == "link" || page == "ring") light.home = false }
    CompositionLocalProvider(LocalPaperLight provides light) {
        Row(Modifier.fillMaxSize().background(if (wide) Cv.colors.fill else Cv.colors.bg)) {
            if (wide) Spacer(Modifier.width(248.dp))
            Box((if (wide) Modifier.padding(8.dp) else Modifier).weight(1f).fillMaxHeight().clip(paper).background(Cv.colors.bg)) {
                PaperLightLayer(light, if (wide) 20.dp else 0.dp, Modifier.matchParentSize())
                if (bare) Bare(light, page, act) else Column(Modifier.safeDrawingPadding().padding(horizontal = 24.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("home" to "홈", "roll" to "스크롤", "link" to "연결", "ring" to "테두리").forEach { (k, t) -> Tap(t, page == k) { page = k } }
                        Tap("색", false, onColor)
                        Tap("밝기", false, onDark)
                    }
                    when (page) { "home" -> Home(light, act); "roll" -> Roll(light); "link" -> Link(act); else -> Rings(act) }
                }
            }
        }
    }
}

/** 버튼 없이 빛만. 기준 그림과 화소로 견줄 때. */
@Composable
private fun Bare(light: PaperLight, page: String, act: String?) {
    LaunchedEffect(page) { light.home = page == "home" }
    if (page == "link") Box(Modifier.fillMaxSize(), Alignment.Center) {
        val glow = LinkGlow.valueOf(act ?: "Find")
        val bar = glow == LinkGlow.Live
        val shape = RoundedCornerShape(28.dp)
        Box(Modifier.size(if (bar) 443.dp else 459.dp, if (bar) 64.dp else 240.dp).background(Cv.colors.sheet, shape)) { LinkLight(glow, shape, Modifier.matchParentSize()) }
    }
}

@Composable
private fun Tap(text: String, on: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Box(Modifier.height(40.dp).clip(shape).background(if (on) Cv.colors.on else Cv.colors.fill).clickable(onClick = onClick).padding(horizontal = 16.dp), Alignment.Center) {
        Text(text, style = Cv.type.item, color = if (on) Cv.colors.inv else Cv.colors.on)
    }
}

@Composable
private fun Home(light: PaperLight, act: String?) {
    var inside by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf(false) }
    fun go(x: Float) { light.enter(x); inside = true }
    LaunchedEffect(inside, search) { light.home = !inside && !search }
    LaunchedEffect(act) {
        if (act == null) return@LaunchedEffect
        delay(1200)
        when (act) { "enter" -> go(.3f); "search" -> search = true; "back" -> { go(.3f); delay(1500); light.back(); inside = false }
            "storm" -> repeat(3) { go(.15f); delay(110); go(.85f); delay(170); light.back(); inside = false; delay(140); go(.5f); delay(260); inside = false; delay(300) } }
    }
    val pill = RoundedCornerShape(28.dp)
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(.15f to "왼쪽에서 들어가기", .5f to "가운데", .85f to "오른쪽").forEach { (x, t) -> Tap(t, false) { go(x) } }
            Tap("돌아오기", inside) { if (inside) light.back(); inside = false }
            Tap("그냥 켜기", false) { inside = false }
            Tap("그냥 끄기", false) { inside = true }
        }
        Box(
            Modifier.fillMaxWidth().height(56.dp).searchLight(search, pill).clip(pill).background(Cv.colors.bg).border(1.dp, Cv.colors.edge, pill).clickable { search = !search }.padding(horizontal = 24.dp),
            Alignment.CenterStart,
        ) { Text(if (search) "검색 닫기" else "모든 프로젝트에서 검색", style = Cv.type.body, color = Cv.colors.sub) }
        Text(if (inside) "프로젝트 · 유리등 항로" else "메인 홈", style = Cv.type.title)
        Words()
    }
}

/** 빛 위에 놓일 수 있는 글자색 모두. */
@Composable
private fun Words() = Column(Modifier.fillMaxHeight().padding(bottom = 96.dp), Arrangement.Bottom) {
    @Composable fun line(t: String, s: TextStyle, c: androidx.compose.ui.graphics.Color) = Text(t, style = s, color = c)
    line("본문 글자 · 등불이 한 번 깜빡인다.", Cv.type.body, Cv.colors.on)
    line("설명 글자 · 유리등 항로 · 하늬의 대사까지", Cv.type.caption, Cv.colors.sub)
    line("페이지 링크 · 유리등", Cv.type.plain, Cv.colors.link)
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { Cv.colors.tones.forEach { Text("하늬", style = Cv.type.item, color = it.name) } }
}

@Composable
private fun Roll(light: PaperLight) {
    LaunchedEffect(Unit) { light.home = false }
    val list = rememberLazyListState()
    ScrollLight(list)
    LazyColumn(Modifier.fillMaxSize(), list, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        items(200) { i -> Text(if (i % 5 == 4) "안개가 문틈으로 들어온다. $i" else "그럼 누구 거지? 이 배에 우리 말고 누가 또 있지? $i", style = Cv.type.body, color = if (i % 5 == 4) Cv.colors.sub else Cv.colors.on) }
    }
}

@Composable
private fun Link(act: String?) {
    var glow by remember { mutableStateOf(LinkGlow.Off) }
    LaunchedEffect(act) {
        if (act == null) return@LaunchedEffect
        if (act != "join") { glow = LinkGlow.valueOf(act); return@LaunchedEffect }
        delay(800); glow = LinkGlow.Find; delay(1900); glow = LinkGlow.Ask; delay(900); glow = LinkGlow.Join; delay(1500); glow = LinkGlow.Live
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("꺼짐", "찾는 중", "확인", "연결하는 중", "편집 중", "실패").forEachIndexed { i, t -> Tap(t, glow.ordinal == i) { glow = LinkGlow.entries[i] } }
    }
    val shape = RoundedCornerShape(28.dp)
    val tall by animateDpAsState(if (glow == LinkGlow.Live) 64.dp else 240.dp, label = "판")
    Box(Modifier.fillMaxSize().padding(bottom = 8.dp), Alignment.BottomCenter) {
        Box(Modifier.width(459.dp).height(tall).clip(shape).background(Cv.colors.sheet).border(1.dp, Cv.colors.line, shape)) {
            LinkLight(glow, shape, Modifier.matchParentSize())
            if (tall > 200.dp) {
                Column(Modifier.padding(24.dp)) { Text("브라우저를 찾는 중", style = Cv.type.heading); Text("최대 30초 · 컴퓨터의 웹 버전은 열어 둔 채로", style = Cv.type.note, color = Cv.colors.sub) }
                Row(Modifier.align(Alignment.BottomCenter).padding(24.dp), Arrangement.spacedBy(8.dp)) {
                    listOf("취소", "연결").forEach { Box(Modifier.weight(1f).height(48.dp).background(Cv.colors.fill, RoundedCornerShape(24.dp)), Alignment.Center) { Text(it, style = Cv.type.strong) } }
                }
            } else Column(Modifier.align(Alignment.CenterStart).padding(horizontal = 24.dp)) { Text("웹에서 편집 중", style = Cv.type.strong); Text("크롬 · 맥 · 여기서는 읽기 전용", style = Cv.type.caption) }
        }
    }
}

@Composable
private fun Rings(act: String?) {
    var n by remember { mutableIntStateOf(0) }
    LaunchedEffect(act) { if (act == "land") { delay(1200); n++ } }
    Tap("놓기", false) { n++ }
    val card = RoundedCornerShape(16.dp)
    val bubble = RoundedCornerShape(4.dp, 20.dp, 20.dp, 20.dp)
    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(56.dp)) {
        Box(Modifier.fillMaxWidth().height(64.dp).landingLight(n, card).background(Cv.colors.bg, card).border(1.dp, Cv.colors.line, card), Alignment.Center) { Text("카드 · 아래 가운데에서", style = Cv.type.item) }
        Box(Modifier.landingLight(n, bubble, from = androidx.compose.ui.geometry.Offset.Zero).background(Cv.colors.tones[0].container, bubble).padding(16.dp, 12.dp)) { Text("말풍선 · 왼쪽 위에서", style = Cv.type.body, color = Cv.colors.tones[0].name) }
        Text("면이 없는 줄 · 바깥으로 띄움", Modifier.landingLight(n, RoundedCornerShape(12.dp), pad = DpSize(12.dp, 8.dp), power = .7f), style = Cv.type.body)
        Box(Modifier.size(56.dp).landingLight(n, RoundedCornerShape(50)).background(Cv.colors.fill, RoundedCornerShape(50)))
    }
}
