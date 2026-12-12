package app.civilight.pro.weblink

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.Hairline
import app.civilight.pro.core.designsystem.ListRow
import app.civilight.pro.core.designsystem.SectionLabel
import app.civilight.pro.core.link.LinkCode
import app.civilight.pro.core.link.LinkPhase
import app.civilight.pro.core.ui.CvModalBottomSheet
import app.civilight.pro.core.ui.WebLinkSlots
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning

/** 디버그 빌드가 채우는 QR 무선 연결 조각([app.civilight.pro.core.ui.LocalWebLinkSlots]). */
object DebugWebLinkSlots : WebLinkSlots {
    @Composable
    override fun SettingsSection() = WebLinkSettingsSection()
}

/**
 * 설정 › 「연결」(확정 시안 `design/qr-wireless/` PhoneSettings · PhoneConfirm, 2026-12-10). 7절 6번. 디버그 빌드만.
 * - 「웹에 연결」 → 구글 코드 스캐너(카메라 권한 없음)로 QR 찍기 → Civilight 연결 QR이면 「이 브라우저와 연결할까요?」 →
 *   「연결」 → 이어지면 「웹에서 고치는 중」(4번)이 뜨고, 여기 「연결된 브라우저」에 이름과 「끊기」.
 * - 연결하는 중 · 실패 · 끊김은 「웹에 연결」 아래 글로 알린다(시안에 없는 상태라 문구는 질문으로 남김).
 */
@Composable
fun WebLinkSettingsSection() {
    val ctx = LocalContext.current
    val activity = LocalActivity.current
    val web = WebLink.of(ctx)
    val status by web.link.status.collectAsState()
    var scanned by remember { mutableStateOf<String?>(null) }
    // 「연결」을 누를 때 한 번 묻는 권한 — 답을 받은 뒤 잇는다(거절해도 연결은 시도한다).
    // - 근거리 네트워크(Android 17+, ACCESS_LOCAL_NETWORK): 없으면 같은 와이파이 직접 연결이 막혀 휴대폰 데이터로 돌아간다
    //   (폴드8 2026-12-12 확인).
    // - 알림(13+): 알림 막대 「웹과 연결됨 · 끊기」(7번). 거절하면 알림 막대에만 안 보인다.
    var pendingCode by remember { mutableStateOf<String?>(null) }
    val askPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        pendingCode?.let(web::connect)
        pendingCode = null
    }
    val connecting = status.phase in setOf(LinkPhase.Relay, LinkPhase.Knocking, LinkPhase.Answering)

    fun scan() {
        val options = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).enableAutoZoom().build()
        val scanner = if (activity != null) GmsBarcodeScanning.getClient(activity, options) else GmsBarcodeScanning.getClient(ctx, options)
        scanner.startScan()
            .addOnSuccessListener { code ->
                val raw = code.rawValue.orEmpty().trim()
                if (LinkCode.parse(raw) != null) scanned = raw
                else Toast.makeText(ctx, "Civilight 연결 QR이 아니에요. 웹에 뜬 연결 QR을 찍어 주세요.", Toast.LENGTH_LONG).show()
            }
            .addOnFailureListener { e -> Toast.makeText(ctx, "QR을 찍지 못했어요 · ${e.message ?: "Google Play 서비스를 확인해 주세요"}", Toast.LENGTH_LONG).show() }
    }

    SectionLabel("연결")
    ListRow(
        title = "웹에 연결",
        supporting = when {
            connecting -> "연결하는 중…"
            status.channelOpen -> "QR을 찍어 브라우저에서 이 휴대폰의 파일을 고쳐요"
            status.phase == LinkPhase.Failed || status.phase == LinkPhase.Lost -> status.message ?: "연결하지 못했어요"
            else -> "QR을 찍어 브라우저에서 이 휴대폰의 파일을 고쳐요"
        },
        leading = { Icon(Icons.Outlined.QrCodeScanner, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        trailing = { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        onClick = if (connecting) null else ({ scan() }),
    )
    if (status.channelOpen) {
        SectionLabel("연결된 브라우저")
        ListRow(
            title = status.browser ?: WebLink.DEFAULT_BROWSER,
            supporting = "지금 연결됨",
            leading = { Icon(Icons.Outlined.Link, contentDescription = null, tint = Cv.colors.link) },
            trailing = { OutlinedButton(onClick = web::disconnect) { Text("끊기") } },
        )
    }
    Hairline(Modifier.padding(top = 4.dp))

    scanned?.let { code ->
        ConfirmSheet(
            onCancel = { scanned = null },
            onConnect = {
                scanned = null
                val missing = buildList {
                    if (Build.VERSION.SDK_INT >= 37) add(ACCESS_LOCAL_NETWORK)
                    if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
                }.filter { ContextCompat.checkSelfPermission(ctx, it) != PackageManager.PERMISSION_GRANTED }
                if (missing.isEmpty()) web.connect(code)
                else {
                    pendingCode = code
                    askPermissions.launch(missing.toTypedArray())
                }
            },
        )
    }
}

/** 「이 브라우저와 연결할까요?」. 찍은 QR에는 브라우저 이름이 없어(웹이 offer에야 붙일 수 있음) 「웹 브라우저」로 보인다. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConfirmSheet(onCancel: () -> Unit, onConnect: () -> Unit) {
    CvModalBottomSheet(onDismissRequest = onCancel) {
        Column(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column {
                Text("이 브라우저와 연결할까요?", style = MaterialTheme.typography.headlineSmall)
                Box(Modifier.padding(top = 6.dp).width(36.dp).height(1.dp).background(Cv.colors.hairline))
            }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Cv.colors.linkContainer)
                    .border(1.dp, Cv.colors.hairline, RoundedCornerShape(14.dp)).padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Outlined.Link, contentDescription = null, tint = Cv.colors.link, modifier = Modifier.size(22.dp))
                Column {
                    Text(WebLink.DEFAULT_BROWSER, style = MaterialTheme.typography.titleMedium)
                    Text("방금 찍은 QR", fontSize = 13.sp, color = Cv.colors.meta)
                }
            }
            Text(
                "연결하면 그 브라우저에서 이 휴대폰의 서재를 열고 고칠 수 있어요. 연결하는 동안 휴대폰에서는 읽기만 돼요. 직접 띄운 QR이 아니면 연결하지 마세요.",
                fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) { Text("취소") }
                Button(onClick = onConnect, modifier = Modifier.weight(1f)) { Text("연결") }
            }
        }
    }
}

/** Android 17(API 37) 근거리 네트워크 권한. compileSdk 상수 대신 글자로(디버그 매니페스트에 선언). */
private const val ACCESS_LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"
