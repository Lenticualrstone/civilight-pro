package app.civilight.pro.partslab

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.*
import app.civilight.pro.core.plugin.ThemeParser

/** 바탕 부품을 한눈에(디버그 전용). `--ei page 0..3 --ez dark true --es theme mono-ink --es font Serif`. */
class PartsLabActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val page = intent.getIntExtra("page", 0)
        val dark = intent.getBooleanExtra("dark", false)
        val id = intent.getStringExtra("theme") ?: "lilac-raven"
        val font = runCatching { CvFontChoice.valueOf(intent.getStringExtra("font") ?: "Default") }.getOrDefault(CvFontChoice.Default)
        val tokens = ThemeParser.parse(assets.open("themes/$id.theme.json").bufferedReader().readText())
        setContent {
            CivilightTheme(tokens, dark, font) {
                OverlayHost(Modifier.background(Cv.colors.bg)) {
                    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                        when (page) { 0 -> Lists(); 1 -> Controls(); 2 -> Overlays(); else -> Side() }
                    }
                }
            }
        }
    }
}

@Composable
private fun Lists() {
    val t = Cv.colors.tones
    TopBar("1장 · 첫 번째 등", onBack = {}, onTitle = {}, crumbs = listOf(Crumb("위키") {}, Crumb("인물") {}, Crumb("하늬"))) { SaveLabel(SaveMark.Saved); IconBtn(Ic.Undo, "되돌리기", {}); IconBtn(Ic.More, "더 보기", {}) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).page().padding(top = 12.dp)) {
        Text("유리등 항로", style = Cv.type.title)
        Text("안개 바다를 건너는 등대선의 견습 항해사 이야기.", style = Cv.type.note, color = Cv.colors.sub)
        PropRow("역할") { Text("견습 항해사", style = Cv.type.plain) }
        PropRow("소속", line = true) { Text("등불조합", style = Cv.type.plain, color = Cv.colors.link) }
        Section("원고", action = { SectionIcon(Ic.Plus, "새 장", {}) })
        CvRow("1장 · 첫 번째 등", onClick = {}, trail = "오늘")
        CvRow("2장 · 젖은 발자국", onClick = {}, trail = "어제", line = true)
        QuietButton("새 장", {}, icon = Ic.Plus, edge = EdgeAlign.Start)
        Section("인물", action = { QuietButton("모두 보기", {}, edge = EdgeAlign.End) })
        CvRow("하늬", onClick = {}, desc = "견습 항해사", lead = { Face("하늬", t[0]) }, selected = true)
        CvRow("무진", onClick = {}, desc = "「여름별」의 선장", lead = { Face("무진", t[1]) }, end = { RowAction("복원", {}) })
        CvRow("라온, 북항에서 가장 오래 살아남은 밀수선의 세 번째 선장", onClick = {}, desc = "밀수선단", lead = { Face("라온", t[2]) }, trail = "12월 20일", line = true)
        CvRow("소라", onClick = {}, lead = { Face("소라", toneOf(0xFFCC3355, Cv.colors.dark), size = 40.dp, ring = true) }, line = true, end = { RowCheck(true) })
        CvRow("인물", onClick = {}, lead = { RowIcon(Ic.User) }, trail = "4", line = true, minHeight = 48.dp)
        CvRow("유리등 항로", onClick = {}, desc = "원고 3장 · 페이지 14", lead = { ProjectMark("유리등 항로", t[3]) }, line = true, end = { RowIconAction(Ic.StarOn, "즐겨찾기", {}, Cv.colors.gold) })
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { Face("미르", t[3], size = 48.dp); Face("", t[0], size = 40.dp); Face("하늬", t[0], size = 32.dp) }
    }
}

@Composable
private fun Controls() {
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("소라") }
    var chip by remember { mutableIntStateOf(0) }
    var mode by remember { mutableIntStateOf(0) }
    var on by remember { mutableStateOf(true) }
    TopBar("입력과 고르기", onMenu = {}) { IconBtn(Ic.Fit, "맞추기", {}); IconBtn(Ic.More, "더 보기", {}) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).page().padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { PrimaryButton("이어 쓰기", {}); SecondaryButton("가져오기", {}, icon = Ic.Download); QuietButton("새 장", {}, icon = Ic.Plus) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { PrimaryButton("새 인물", {}, icon = Ic.Plus); PrimaryButton("삭제", {}, danger = true); SecondaryButton("꺼짐", {}, enabled = false) }
        PrimaryButton("새 프로젝트", {}, Modifier.fillMaxWidth(), icon = Ic.Plus)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { PrimaryButton("내보내는 중", {}, busy = true); RoundAction(Ic.Send, "보내기", {}, true); RoundAction(Ic.Send, "보내기", {}, false); AddButton("추가", {}) }
        CvSearch(a, { a = it }, "모든 프로젝트에서 검색")
        LabeledField("이름") { CvField(b, { b = it }, "이름", error = if (b == "하늬") "같은 이름의 인물 있음" else null) }
        CvField(a, { a = it }, "한 줄 설명", placeholder = "예: 북항의 등지기", singleLine = false)
        ChipRow { listOf("전체 3", "페이지 2", "원고 1", "메모 12", "휴지통").forEachIndexed { i, s -> CvChip(s, i == chip, { chip = i }) } }
        CvModes(listOf("대사", "지침", "장면"), mode, { mode = it })
        SwitchRow("인물 색", on, { on = it }, desc = "말풍선과 이름에 색 표시")
        SwitchRow("잠금", !on, { on = !it }, line = true)
        CvStrip(Ic.Lock, "새 버전에서 만든 파일 · 읽기 전용", action = "자세히")
        CvStrip(Ic.Alert, "저장 공간 부족 · 쓴 글은 화면에 그대로", action = "다시 저장")
        FillCard { CvRow("밝기", onClick = {}, lead = { RowIcon(Ic.Theme) }, trail = "기기 설정에 맞춤", bleed = false); CvRow("글꼴", onClick = {}, lead = { RowIcon(Ic.Text) }, trail = "기본", bleed = false, line = true) }
        Box(Modifier.height(80.dp))
    }
}

@Composable
private fun Overlays() {
    var menu by remember { mutableStateOf(false) }
    var block by remember { mutableStateOf(false) }
    var low by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    val confirm = LocalConfirm.current
    val notice = LocalNotice.current
    val items = listOf(MenuItem("관계도에서 보기", Ic.Board) {}, MenuItem("프로필 변경", Ic.Image) {}, MenuItem("페이지 종류 변경", Ic.Swap) {}, MenuItem("보관함으로 이동", Ic.Book) {}, MenuItem("삭제", Ic.Trash, danger = true) { confirm.ask("「하늬」 삭제", "휴지통으로 이동 · 30일 뒤 영구 삭제", "삭제", true) { notice.show("하늬 삭제됨", "되돌리기") } })
    TopBar("떠오르는 것", onMenu = {}) { Box { IconBtn(Ic.More, "더 보기", { menu = true }); CvMenu(menu, { menu = false }, items) } }
    Column(Modifier.fillMaxSize().page().padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SecondaryButton("시트", { sheet = true })
        SecondaryButton("영구 삭제", { confirm.ask("「겨울섬의 선장」 영구 삭제", "복원 불가", "영구 삭제", true) { notice.show("영구 삭제됨") } })
        SecondaryButton("복원", { confirm.ask("「겨울섬의 선장」 복원", "위키 › 인물의 원래 자리로", "복원") { notice.show("복원됨 · 위키 › 인물", "열기") } })
        CvField(name, { name = it }, "이름")
        Box(Modifier.fillMaxWidth()) { CvRow("하늬", onClick = {}, onLongClick = { block = true }, desc = "꾹 눌러 메뉴"); CvMenu(block, { block = false }, items, MenuPlace.Block) }
        Box(Modifier.weight(1f))
        Box { SecondaryButton("아래쪽 메뉴", { low = true }); CvMenu(low, { low = false }, items.take(3)) }
    }
    CvSheet(sheet, { sheet = false }, "새 페이지", footer = { PrimaryButton("만들기", { sheet = false }, Modifier.fillMaxWidth(), enabled = name.isNotBlank()) }) {
        LabeledField("이름") { CvField(name, { name = it }, "이름") }
        repeat(12) { CvRow("줄 $it", onClick = {}, line = it > 0) }
    }
}

@Composable
private fun Side() = Row(Modifier.fillMaxSize().background(Cv.colors.bg).padding(8.dp)) {
    var open by remember { mutableStateOf(true) }
    Column(Modifier.width(240.dp).background(Cv.colors.fill, PanelShape).padding(8.dp)) {
        SideTitle("유리등 항로", {}, "프로젝트 전환")
        SideRow("검색", {}, icon = Ic.Search)
        SideRow("홈", {}, icon = Ic.Home)
        SideRow("원고", {}, icon = Ic.Pen, count = "3", fold = open, onFold = { open = !open })
        if (open) { SideRow("1장 · 첫 번째 등", {}, indent = true, selected = true); SideRow("2장 · 젖은 발자국", {}, indent = true) }
        SideRow("위키", {}, icon = Ic.Book, count = "14", fold = false)
        SideRow("관계도", {}, icon = Ic.Board)
        Box(Modifier.weight(1f))
        SideRow("메모", {}, icon = Ic.Note)
        SideRow("설정", {}, icon = Ic.Gear)
    }
}
