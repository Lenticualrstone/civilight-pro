package app.civilight.pro.linklab

import android.content.ClipboardManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.civilight.pro.core.link.LinkPhase
import app.civilight.pro.core.link.LinkStatus
import app.civilight.pro.core.link.PhoneLink
import app.civilight.pro.weblink.WebLink

/**
 * 디버그 빌드 전용 — QR 무선 연결 「연결만 해 보기」(artifact 저장소 research/qr-wireless-edit.md 7절 1번).
 * 웹 QR 글(`CVL1.<방>.<비밀>`)을 붙여 넣고 연결 → 데이터 채널이 열리는지, ping/pong 왕복 시간을 본다.
 * 7절 3번 「파일 연결」: 이 앱의 저장 폴더(`projects/` · `notes/` · `themes/`)를 웹에 보내고, 웹이 고친 것을 저장한다.
 * - 디버그 앱은 applicationId가 `.debug`라 저장 폴더가 정식 앱과 따로다 — 정식 앱 파일은 건드리지 않는다.
 * - 가린 프로젝트는 앱 설정의 `hiddenProjects`로 걸러 보내지 않고, 쓰기도 거절한다(기밀 서고는 다음 단계).
 * - 연결은 앱에 하나([WebLink])라 이 화면을 닫아도 이어진다. 이어진 동안 앱 화면은 읽기만이고(7절 4번),
 *   웹이 고친 것은 열린 화면이 바로 다시 읽는다.
 *
 * 런처에는 안 보이고 adb로 연다:
 * adb shell am start -n app.civilight.pro.debug/app.civilight.pro.linklab.LinkLabActivity [--es code CVL1.…] [--ez auto true]
 */
class LinkLabActivity : ComponentActivity() {
    private val web by lazy { WebLink.of(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) // 시험 중 화면이 꺼져 끊기지 않게
        val start = intent.getStringExtra("code").orEmpty()
        if (start.isNotBlank() && intent.getBooleanExtra("auto", false)) web.connectNow(start)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                LinkLab(
                    link = web.link,
                    initialCode = start,
                    paste = {
                        getSystemService(ClipboardManager::class.java)?.primaryClip
                            ?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
                    },
                    connect = { code, keep -> web.connectNow(code, keep) },
                    again = { code, keep -> web.again(code, keep) },
                )
            }
        }
    }

}

@Composable
private fun LinkLab(link: PhoneLink, initialCode: String, paste: () -> String, connect: (String, Boolean) -> Unit, again: (String, Boolean) -> Unit) {
    val status by link.status.collectAsState()
    val log by link.log.collectAsState()
    var code by rememberSaveable { mutableStateOf(initialCode) }
    var keep by rememberSaveable { mutableStateOf(false) }
    val kept by link.kept.collectAsState()
    val busy = status.phase in setOf(LinkPhase.Relay, LinkPhase.Knocking, LinkPhase.Confirming, LinkPhase.Answering, LinkPhase.Open)

    Column(
        Modifier.fillMaxSize().background(Color(0xFF111111)).safeDrawingPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("연결 시험(개발용)", fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Text(
                "웹의 QR 글을 붙여 넣고 연결 · 이 디버그 앱의 서재를 웹에 보내고 웹에서 고친 것을 저장",
                fontSize = 14.sp, color = Color(0xFFB0B0B0),
            )
            OutlinedTextField(
                value = code,
                onValueChange = { code = it },
                label = { Text("연결 코드") },
                placeholder = { Text("CVL1.…") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { code = paste().trim() }) { Text("붙여넣기") }
                // 이어진 동안에는 끊고 다시. 기억한 컴퓨터면 QR 글 없이도 된다.
                Button(onClick = { if (busy) again(code, keep) else connect(code, keep) }, enabled = code.isNotBlank() || (busy && status.kept != null)) { Text(if (busy) "다시 연결" else "연결") }
                OutlinedButton(onClick = { link.disconnect() }, enabled = busy) { Text("끊기") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(keep, { keep = it })
                Text("이 컴퓨터 기억", fontSize = 14.sp, color = Color.White, modifier = Modifier.weight(1f))
                kept.firstOrNull()?.let { k -> OutlinedButton(onClick = { link.connectKept(k.id, "연결 시험") }, enabled = !busy) { Text("기억한 컴퓨터로") } }
            }
            StatusCard(status)
            Text("기록", fontSize = 13.sp, color = Color(0xFF8A8A8A))
        }
        LazyColumn(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().weight(1f)
                .background(Color(0xFF1B1B1B), RoundedCornerShape(8.dp)).padding(8.dp),
        ) {
            items(log) { line ->
                Text(line, fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = Color(0xFFD0D0D0), modifier = Modifier.padding(vertical = 2.dp))
            }
        }
    }
}

@Composable
private fun StatusCard(s: LinkStatus) {
    Column(
        Modifier.fillMaxWidth().background(Color(0xFF1B1B1B), RoundedCornerShape(8.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (s.channelOpen) "데이터 채널 열림" else "데이터 채널 닫힘",
                fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                color = if (s.channelOpen) Color(0xFF7FD18B) else Color(0xFFB0B0B0),
            )
        }
        Field("단계", phaseLabel(s))
        if (s.relays > 0) Field("중계", "${s.relays}개 붙음")
        s.openAfterMs?.let { Field("열리기까지", "%.1f초".format(it / 1000.0)) }
        s.route?.let { Field("경로(내 쪽 ↔ 웹 쪽)", it) }
        Field(
            "왕복 시간",
            if (s.pongs == 0) "—" else "최근 ${s.lastRttMs}ms · 최소 ${s.minRttMs}ms · 최대 ${s.maxRttMs}ms · ${s.pongs}회",
        )
        if (s.filesMode) Field(
            "파일",
            "서재 " + (s.sentFiles?.let { "${it}개 보냄" } ?: "아직") + " · 저장 ${s.saved} · 거절 ${s.refused}",
        )
        s.fail?.let { Text("까닭: $it", fontSize = 14.sp, color = Color(0xFFE6B566)) }
    }
}

@Composable
private fun Field(name: String, value: String) {
    Row {
        Text(name, fontSize = 14.sp, color = Color(0xFF8A8A8A), modifier = Modifier.widthIn(min = 132.dp))
        Text(value, fontSize = 14.sp, color = Color.White)
    }
}

private fun phaseLabel(s: LinkStatus): String = when (s.phase) {
    LinkPhase.Idle -> "대기"
    LinkPhase.Relay -> "공개 중계에 붙는 중"
    LinkPhase.Knocking -> "웹 응답 기다리는 중"
    LinkPhase.Confirming -> "휴대폰 확인 기다리는 중"
    LinkPhase.Answering -> "WebRTC 연결 맺는 중"
    LinkPhase.Open -> "연결됨"
    LinkPhase.Lost -> "끊김"
    LinkPhase.Failed -> "실패"
}
