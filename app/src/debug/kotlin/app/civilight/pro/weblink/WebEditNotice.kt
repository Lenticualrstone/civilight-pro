package app.civilight.pro.weblink

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.ui.LocalAppContainer

/**
 * 「웹에서 고치는 중」(확정 시안 `design/qr-wireless/` PhoneConnected, 2026-12-10). 디버그 빌드만.
 * 웹과 이어져 휴대폰이 읽기만일 때 앱 화면을 덮는다. 「읽기 전용으로 둘러보기」(또는 뒤로)로 닫으면 잠긴 채 앱을 볼 수 있고,
 * 「연결 끊기」로 끊으면 잠금이 풀린다. 아래에 「웹에 보이는 것」 카드(기밀 서고 「웹에서도 열기」, [WebVaultCard]).
 * - 이름 아래 경로: 이어진 경로가 host면 「같은 와이파이」, 아니면 「인터넷으로 연결」(확정 시안 2026-12-12 결정 2).
 */
@Composable
fun WebEditNotice() {
    val app = LocalAppContainer.current
    val editor by app.webEdit.active.collectAsState()
    val web = WebLink.of(LocalContext.current)
    val browsing by web.browsing.collectAsState()
    val status by web.link.status.collectAsState()
    val by = editor ?: return
    if (browsing) return

    BackHandler { web.browse() }
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 480.dp).fillMaxSize().padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(56.dp))
                Box(
                    Modifier.size(64.dp).clip(CircleShape).background(Cv.colors.linkContainer)
                        .border(1.dp, Cv.colors.hairline, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Outlined.Link, contentDescription = null, tint = Cv.colors.link, modifier = Modifier.size(28.dp)) }
                Spacer(Modifier.height(10.dp))
                Text("웹에서 고치는 중", style = MaterialTheme.typography.headlineSmall.copy(fontSize = 24.sp))
                Box(Modifier.padding(top = 6.dp).width(36.dp).height(1.dp).background(Cv.colors.hairline))
                Spacer(Modifier.height(10.dp))
                Text(listOfNotNull(by.browser, status.routeLabel()).joinToString(" · "), fontSize = 13.sp, color = Cv.colors.meta)
                Spacer(Modifier.height(20.dp))
                Text(
                    "연결하는 동안 휴대폰에서는 읽기만 돼요. 앱을 닫아도 알림 막대에서 연결이 이어져요.",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
                Spacer(Modifier.height(20.dp))
                WebVaultCard(web, by.browser)
                Spacer(Modifier.weight(1f))
                Column(Modifier.fillMaxWidth().padding(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = web::browse, modifier = Modifier.fillMaxWidth()) { Text("읽기 전용으로 둘러보기") }
                    Button(onClick = web::disconnect, modifier = Modifier.fillMaxWidth()) { Text("연결 끊기") }
                }
            }
        }
    }
}
