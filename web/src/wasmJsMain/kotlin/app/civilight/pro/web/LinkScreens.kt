package app.civilight.pro.web

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.AppContainer
import app.civilight.pro.core.designsystem.CivilightTheme
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.isDark
import kotlinx.coroutines.delay

/*
 * 연결 전 · 끊긴 뒤 화면. 시안: artifact 저장소 design/qr-wireless(미확정) — 탐정 테마 부품(검은 띠 · 금 선 · 명조 제목)만 쓴다.
 */

@Composable
internal fun LinkTheme(model: PhoneLinkModel, content: @Composable () -> Unit) {
    ThemeOf(model.themeContainer) {
        Surface(color = MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.onBackground, modifier = Modifier.fillMaxSize()) {
            content()
        }
    }
}

/** 앱 밖(연결 화면 · 좁은 화면의 연결 띠)에서도 앱과 같은 테마를 입힌다. */
@Composable
internal fun ThemeOf(c: AppContainer, content: @Composable () -> Unit) {
    val settings by c.settings.settings.collectAsState()
    val themes by c.themes.themes.collectAsState()
    val tokens = remember(settings.themeId, themes) { c.themes.byId(settings.themeId) }
    CivilightTheme(tokens, isDark(settings.darkMode), content)
}

/** 제목 밑 짧은 금 선(탐정 테마 표식). */
@Composable
private fun GoldHair(width: Int = 48, onBand: Boolean = false) =
    Box(Modifier.padding(top = 8.dp).width(width.dp).height(1.dp).background(if (onBand) Cv.colors.markOnBand else Cv.colors.markLine))

@Composable
private fun SerifTitle(text: String, center: Boolean = false) {
    Column(horizontalAlignment = if (center) Alignment.CenterHorizontally else Alignment.Start) {
        Text(text, style = MaterialTheme.typography.headlineMedium)
        GoldHair()
    }
}

/** 넓은 화면: 왼쪽 검은 띠(사이드바 자리) + 오른쪽 종이. 좁으면 종이만. */
@Composable
private fun BandFrame(wide: Boolean, bandNote: String, bandFoot: String, content: @Composable () -> Unit) {
    if (!wide) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }; return }
    Row(Modifier.fillMaxSize()) {
        Surface(color = Cv.colors.band, contentColor = Cv.colors.onBand, modifier = Modifier.width(264.dp).fillMaxHeight()) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 24.dp)) {
                Text("Civilight", style = MaterialTheme.typography.headlineSmall)
                GoldHair(onBand = true)
                Spacer(Modifier.height(28.dp))
                Text(bandNote, style = MaterialTheme.typography.bodySmall, color = Cv.colors.subtleOnBand)
                Spacer(Modifier.weight(1f))
                Box(Modifier.fillMaxWidth().height(1.dp).background(Cv.colors.onBand.copy(alpha = 0.15f)))
                Text(bandFoot, style = MaterialTheme.typography.bodySmall, color = Cv.colors.subtleOnBand, modifier = Modifier.padding(top = 14.dp))
            }
        }
        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) { content() }
    }
}

@Composable
internal fun ConnectScreen(model: PhoneLinkModel, wide: Boolean) {
    val phase = model.phase
    BandFrame(wide, "휴대폰과 연결하면 여기에 휴대폰 서재가 나타나요.", "연결된 휴대폰 없음") {
        val card = Modifier
            .padding(24.dp)
            .widthIn(max = 860.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, Cv.colors.hairline, RoundedCornerShape(20.dp))
            .padding(if (wide) 48.dp else 28.dp)
        if (wide) {
            Row(card, horizontalArrangement = Arrangement.spacedBy(56.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { ConnectSteps() }
                QrSide(model, phase)
            }
        } else {
            Column(card.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                ConnectSteps()
                QrSide(model, phase)
            }
        }
    }
}

@Composable
private fun ConnectSteps() {
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        SerifTitle("휴대폰과 연결하기")
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Step(1, "휴대폰에서 Civilight를 열어요")
            Step(2, "설정 › 웹에 연결을 눌러요")
            Step(3, "이 QR을 찍어요")
        }
        Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Cv.colors.hairline))
            Text("파일은 휴대폰에만 있어요. 이 브라우저에는 남기지 않아요.", style = MaterialTheme.typography.bodySmall, color = Cv.colors.meta, modifier = Modifier.padding(top = 10.dp))
            Text("연결하는 동안 휴대폰에서는 읽기만 돼요.", style = MaterialTheme.typography.bodySmall, color = Cv.colors.meta)
        }
    }
}

@Composable
private fun Step(n: Int, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(24.dp).border(1.dp, Cv.colors.markLine, CircleShape), contentAlignment = Alignment.Center) {
            Text("$n", style = MaterialTheme.typography.labelMedium, color = Cv.colors.mark)
        }
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun QrSide(model: PhoneLinkModel, phase: LinkPhase) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        val boxMod = Modifier.size(252.dp)
        when {
            phase is LinkPhase.Connecting -> Box(boxMod, contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.dp, color = Cv.colors.glow)
                    Text(phase.device, style = MaterialTheme.typography.titleMedium)
                    Text(if (phase.loading) "휴대폰 서재를 받는 중…" else "연결하는 중…", style = MaterialTheme.typography.bodySmall, color = Cv.colors.meta)
                }
            }
            phase is LinkPhase.Waiting && phase.qr != null -> QrBox(phase.qr, boxMod)
            phase is LinkPhase.Waiting && phase.relayFailed -> Box(boxMod, contentAlignment = Alignment.Center) {
                Text("연결 서버에 닿지 않아요.\n인터넷 연결을 확인해 주세요.", style = MaterialTheme.typography.bodyMedium, color = Cv.colors.meta)
            }
            else -> Box(boxMod, contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.dp, color = Cv.colors.meta)
            }
        }
        if (phase is LinkPhase.Waiting) {
            if (phase.declined) Text("휴대폰에서 연결을 취소했어요", style = MaterialTheme.typography.bodySmall, color = Cv.colors.meta)
            if (phase.connectFailed) Text("연결하지 못했어요. 같은 와이파이에서 다시 찍어 주세요.", style = MaterialTheme.typography.bodySmall, color = Cv.colors.meta)
            if (phase.qr != null) Countdown(phase.expiresAt)
            OutlinedButton(onClick = { model.renew() }) { Text(if (phase.relayFailed) "다시 시도" else "새 코드") }
        }
    }
}

@Composable
private fun Countdown(expiresAt: Double) {
    var now by remember { mutableStateOf(nowMs()) }
    LaunchedEffect(expiresAt) { while (true) { now = nowMs(); delay(1000) } }
    val left = ((expiresAt - now) / 1000).toInt().coerceAtLeast(0)
    Text("${left / 60}:${(left % 60).toString().padStart(2, '0')} 뒤 새 코드로 바뀌어요", style = MaterialTheme.typography.bodySmall, color = Cv.colors.meta)
}

/** 시험용: 그린 QR 칸을 연결 층에 남겨 둔다(브라우저 바코드 읽기로 확인). */
private fun setDebugMatrix(rows: String): Unit = js("void (CivLink.debug.on && (CivLink.debug.qrMatrix = rows))")

/** QR(흰 바탕 · 검은 칸, 가장자리 4칸 여백) + 금 모서리 표식. */
@Composable
private fun QrBox(text: String, modifier: Modifier) {
    val qr = remember(text) {
        QrCode.encode(text).also { q -> setDebugMatrix((0 until q.size).joinToString("\n") { y -> (0 until q.size).joinToString("") { x -> if (q[x, y]) "1" else "0" } }) }
    }
    val corner = Cv.colors.markLine
    Box(modifier.semantics { contentDescription = "휴대폰으로 찍을 연결 QR 코드" }) {
        Canvas(Modifier.fillMaxSize()) {
            drawRoundRect(Color.White, cornerRadius = androidx.compose.ui.geometry.CornerRadius(14.dp.toPx()))
            val n = qr.size + 8
            val cell = size.minDimension / n
            for (y in 0 until qr.size) for (x in 0 until qr.size) if (qr[x, y]) {
                drawRect(Color(0xFF111111), Offset((x + 4) * cell, (y + 4) * cell), Size(cell + 0.5f, cell + 0.5f))
            }
            val L = 22.dp.toPx(); val w = 1.5.dp.toPx()
            drawLine(corner, Offset(0f, 0f), Offset(L, 0f), w); drawLine(corner, Offset(0f, 0f), Offset(0f, L), w)
            drawLine(corner, Offset(size.width, size.height), Offset(size.width - L, size.height), w)
            drawLine(corner, Offset(size.width, size.height), Offset(size.width, size.height - L), w)
        }
    }
}

@Composable
internal fun LostScreen(model: PhoneLinkModel, phase: LinkPhase.Lost, wide: Boolean) {
    BandFrame(wide, "연결이 끊겨 휴대폰 서재를 닫았어요.", "끊김 · ${phase.device}") {
        Column(
            Modifier.padding(24.dp).widthIn(max = 520.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(Modifier.size(56.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface).border(1.dp, Cv.colors.hairline, CircleShape), contentAlignment = Alignment.Center) {
                val c = Cv.colors.meta
                Canvas(Modifier.size(22.dp)) {
                    drawLine(c, Offset(0f, size.height), Offset(size.width, 0f), 1.8.dp.toPx())
                    drawCircle(c, size.minDimension / 2.6f, style = Stroke(1.8.dp.toPx()))
                }
            }
            SerifTitle("휴대폰과 연결이 끊겼어요", center = true)
            Text(
                if (phase.pending.isEmpty()) "고친 내용은 모두 휴대폰에 저장됐어요."
                else "휴대폰이 받았다고 알려 온 내용까지 저장됐어요. 아래는 아직 휴대폰에 닿지 않은 것이에요.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (phase.pending.isNotEmpty()) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Cv.colors.markContainer)
                        .border(1.dp, Cv.colors.markLine, RoundedCornerShape(12.dp)).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text("휴대폰에 닿지 않은 파일 ${phase.pending.size}개", style = MaterialTheme.typography.bodyMedium, color = Cv.colors.mark, fontWeight = FontWeight.Medium)
                    // 기밀 서고 파일은 경로를 보이지 않는다(끊기면서 서고가 다시 잠겼으므로).
                    val (vault, open) = phase.pending.distinct().partition { p -> phase.vaultIds.any { p.startsWith("projects/$it/") } }
                    open.take(4).forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = Cv.colors.meta, maxLines = 1) }
                    if (vault.isNotEmpty()) Text("기밀 서고 파일 ${vault.size}개", style = MaterialTheme.typography.bodySmall, color = Cv.colors.meta)
                    Text("다시 연결하면 이어서 보내요. 그 전에 이 창을 닫으면 사라져요.", style = MaterialTheme.typography.bodySmall, color = Cv.colors.meta, modifier = Modifier.padding(top = 4.dp))
                }
            }
            Button(onClick = { model.reconnect() }, modifier = Modifier.padding(top = 8.dp)) { Text("다시 연결") }
        }
    }
}

/** 좁은 화면(사이드바 없음)에서 위에 얹는 연결 띠: 휴대폰 · 저장 상태 · 끊기. */
@Composable
internal fun NarrowLinkStrip(model: PhoneLinkModel) {
    Surface(color = Cv.colors.band, contentColor = Cv.colors.onBand) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(Cv.colors.linkOnBand))
            Text("${model.device} · ${model.status}", style = MaterialTheme.typography.bodySmall, maxLines = 1, modifier = Modifier.weight(1f))
            if (model.vaultOpen) TextButton(onClick = { model.lockVault() }) { Text("서고 잠그기", color = Cv.colors.markOnBand) }
            TextButton(onClick = { model.disconnect() }, enabled = !model.busy) { Text("끊기", color = Cv.colors.onBand) }
        }
    }
}
