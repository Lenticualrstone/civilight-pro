package app.civilight.pro.weblink

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.ui.AuthResult
import app.civilight.pro.core.ui.CvModalBottomSheet
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.LocalHiddenSession
import app.civilight.pro.core.ui.authenticateDevice
import app.civilight.pro.core.ui.eulReul
import app.civilight.pro.core.ui.iGa

/**
 * 「웹에 보이는 것」 카드(확정 시안 `design/qr-wireless/` PhoneHidden, 2026-12-10). 디버그 빌드만. 7절 5번.
 * - 서재 · 즐겨찾기 · 조사 노트는 늘 웹에 보이고, 기밀 서고(가린 프로젝트)는 잠겨 있다.
 * - 「웹에서도 열기」 → 「웹에서도 기밀 서고를 열까요?」 시트와 함께 기기 인증 창(가린 항목과 같은 authenticateDevice) →
 *   성공하면 휴대폰의 가린 항목도 풀고(HiddenSession) 웹에 `vaultOpen` … `vaultEnd`를 보낸다.
 * - 열린 뒤 다시 잠기는 때: 휴대폰 화면이 꺼질 때 · 웹에서 잠글 때(웹이 5분 쓰지 않으면 스스로 `vaultLock`) · 연결이 끊길 때 ·
 *   이 카드의 「잠그기」. 잠그면 `vaultClose`.
 */
@Composable
fun WebVaultCard(web: WebLink, browser: String) {
    val copy = LocalAppCopy.current
    val status by web.link.status.collectAsState()
    var asking by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surface)
            .border(1.dp, Cv.colors.hairline, RoundedCornerShape(16.dp)),
    ) {
        Text(
            "웹에 보이는 것", fontSize = 13.sp, color = Cv.colors.subtle,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Check, contentDescription = null, tint = Cv.colors.link, modifier = Modifier.size(20.dp))
            Box(Modifier.width(12.dp))
            Text("${copy.library} · ${copy.favorites} · ${copy.notes}", modifier = Modifier.weight(1f))
        }
        HorizontalDivider(color = Cv.colors.hairline)
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (status.vaultOpen) Icons.Outlined.LockOpen else Icons.Outlined.Lock, contentDescription = null,
                tint = Cv.colors.mark, modifier = Modifier.size(20.dp),
            )
            Box(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(copy.hidden)
                Text(
                    when {
                        status.vaultSending -> "여는 중…"
                        status.vaultOpen -> "열림 · 웹에도 보여요"
                        else -> "잠김 · 웹에 안 보여요"
                    },
                    fontSize = 13.sp, color = Cv.colors.meta,
                )
            }
            when {
                status.vaultOpen -> OutlinedButton(onClick = { web.closeVault("휴대폰에서 잠금") }) { Text("잠그기") }
                else -> OutlinedButton(onClick = { problem = null; asking = true }, enabled = !status.vaultSending) { Text("웹에서도 열기") }
            }
        }
        problem?.let { Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) }
    }

    if (asking) VaultSheet(
        browser = browser,
        hidden = copy.hidden,
        onResult = { r ->
            asking = false
            when (r) {
                AuthResult.Success -> web.openVault()
                AuthResult.Cancelled -> Unit
                is AuthResult.Unavailable -> problem = r.message
            }
        },
    )
}

/** 「웹에서도 기밀 서고를 열까요?」 — 뜨자마자 기기 인증 창을 함께 띄운다(가린 항목과 같은 방식, 누를 단추 없이). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VaultSheet(browser: String, hidden: String, onResult: (AuthResult) -> Unit) {
    val activity = LocalActivity.current
    val session = LocalHiddenSession.current
    // 한 번만 답한다(시트의 「취소」 뒤에 늦게 온 인증 성공으로 열리지 않게).
    val answered = remember { booleanArrayOf(false) }
    val onDone: (AuthResult) -> Unit = { r -> if (!answered[0]) { answered[0] = true; onResult(r) } }
    LaunchedEffect(Unit) {
        val a = activity ?: return@LaunchedEffect onDone(AuthResult.Unavailable("기기 인증 창을 열 수 없어요."))
        authenticateDevice(a, "웹에서도 $hidden 열기") { r ->
            if (answered[0]) return@authenticateDevice
            if (r == AuthResult.Success) session.unlock()
            onDone(r)
        }
    }
    CvModalBottomSheet(onDismissRequest = { onDone(AuthResult.Cancelled) }) {
        Column(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("웹에서도 ${hidden.eulReul()} 열까요?", style = MaterialTheme.typography.headlineSmall.copy(fontSize = 20.sp), textAlign = TextAlign.Center)
                Box(Modifier.padding(top = 6.dp).width(36.dp).height(1.dp).background(Cv.colors.hairline))
            }
            Text(
                "인증하면 연결된 ${browser}에도 ${hidden.iGa()} 보여요. 웹에서 5분 동안 쓰지 않거나, 휴대폰에서 잠그거나, " +
                    "연결이 끊기면 다시 잠겨요. 웹에서는 화면 캡처를 막지 못해요.",
                fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
            )
            Box(
                Modifier.padding(vertical = 6.dp).size(64.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.Fingerprint, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp)) }
            Text("지문을 대거나 화면 잠금을 풀어 주세요", fontSize = 13.sp, color = Cv.colors.meta)
            TextButton(onClick = { onDone(AuthResult.Cancelled) }) { Text("취소") }
        }
    }
}
