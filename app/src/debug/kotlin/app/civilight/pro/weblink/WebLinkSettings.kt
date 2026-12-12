package app.civilight.pro.weblink

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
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
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.TextButton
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
import app.civilight.pro.core.ui.WebLinkPanel
import app.civilight.pro.core.ui.WebLinkSlots
import app.civilight.pro.core.link.LinkStatus
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning

/** 디버그 빌드가 채우는 QR 무선 연결 조각([app.civilight.pro.core.ui.LocalWebLinkSlots]). */
object DebugWebLinkSlots : WebLinkSlots {
    @Composable
    override fun SettingsSection() = WebLinkSettingsSection()

    /** 앱 패널 「설정」 위 한 줄(확정 시안 2026-12-12 결정 1): 평소 「웹에 연결」, 이어져 있으면 「웹과 연결됨 · 브라우저」. */
    @Composable
    override fun panel(): WebLinkPanel {
        val status by WebLink.of(LocalContext.current).link.status.collectAsState()
        return if (status.channelOpen) WebLinkPanel(connected = true, browser = status.browser ?: WebLink.DEFAULT_BROWSER)
        else WebLinkPanel(connected = false, browser = null)
    }
}

/** 이어진 경로를 사람 말로(확정 시안 2026-12-12 결정 2): 내 쪽 host면 같은 와이파이, 아니면 인터넷. 이어지기 전이면 null. */
fun LinkStatus.routeLabel(): String? {
    val local = route?.substringBefore(" ↔")?.trim() ?: return null
    return if (local == "host") "같은 와이파이" else "인터넷으로 연결"
}

private fun Context.granted(permission: String) =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

/** Android 17+에서 근거리 네트워크 권한이 없는지(없으면 같은 와이파이로 바로 잇지 못하고 휴대폰 데이터로 이어진다). */
fun Context.needsLocalNetwork(): Boolean = Build.VERSION.SDK_INT >= 37 && !granted(ACCESS_LOCAL_NETWORK)

/**
 * 설정 › 「연결」(확정 시안 `design/qr-wireless/` PhoneSettings · PhoneConfirm 2026-12-10, 결정 대기 판 2026-12-12 확정). 디버그 빌드만.
 * - 「웹에 연결」 → 구글 코드 스캐너(카메라 권한 없음)로 QR 찍기 → Civilight 연결 QR이면 바로 찾기 시작.
 * - 웹이 offer에 이름(「Chrome · macOS」)을 붙여 보내면 그때 「이 브라우저와 연결할까요?」(결정 2). 그동안 answer는 미리 만든다.
 * - 「연결」 → 근거리 네트워크 · 알림 권한이 없으면 묻고(결정 3: 확인 창 안 한 줄로 미리 알림), 답을 받은 뒤 answer를 보낸다.
 * - 「취소」 → 웹에 decline. 이어진 뒤 「연결된 브라우저」에 경로(같은 와이파이 · 인터넷으로 연결), 권한이 없으면 「권한 켜기」.
 */
@Composable
fun WebLinkSettingsSection() {
    val ctx = LocalContext.current
    val activity = LocalActivity.current
    val web = WebLink.of(ctx)
    val status by web.link.status.collectAsState()
    val askPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { web.accept() }
    val connecting = status.phase in setOf(LinkPhase.Relay, LinkPhase.Knocking, LinkPhase.Answering)

    fun scan() {
        val options = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).enableAutoZoom().build()
        val scanner = if (activity != null) GmsBarcodeScanning.getClient(activity, options) else GmsBarcodeScanning.getClient(ctx, options)
        scanner.startScan()
            .addOnSuccessListener { code ->
                val raw = code.rawValue.orEmpty().trim()
                if (LinkCode.parse(raw) != null) web.connect(raw)
                else Toast.makeText(ctx, "Civilight 연결 QR이 아니에요. 웹에 뜬 연결 QR을 찍어 주세요.", Toast.LENGTH_LONG).show()
            }
            .addOnFailureListener { e -> Toast.makeText(ctx, "QR을 찍지 못했어요 · ${e.message ?: "Google Play 서비스를 확인해 주세요"}", Toast.LENGTH_LONG).show() }
    }

    SectionLabel("연결")
    ListRow(
        title = "웹에 연결",
        supporting = when {
            connecting || status.phase == LinkPhase.Confirming -> "연결하는 중…"
            status.channelOpen -> "QR을 찍어 브라우저에서 이 휴대폰의 파일을 고쳐요"
            status.phase == LinkPhase.Failed || status.phase == LinkPhase.Lost -> status.message ?: "연결하지 못했어요"
            else -> "QR을 찍어 브라우저에서 이 휴대폰의 파일을 고쳐요"
        },
        leading = { Icon(Icons.Outlined.QrCodeScanner, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        trailing = { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        onClick = if (connecting || status.phase == LinkPhase.Confirming) null else ({ scan() }),
    )
    if (status.channelOpen) {
        SectionLabel("연결된 브라우저")
        ListRow(
            title = status.browser ?: WebLink.DEFAULT_BROWSER,
            supporting = listOfNotNull("지금 연결됨", status.routeLabel()).joinToString(" · "),
            leading = { Icon(Icons.Outlined.Link, contentDescription = null, tint = Cv.colors.link) },
            trailing = { OutlinedButton(onClick = web::disconnect) { Text("끊기") } },
        )
        if (ctx.needsLocalNetwork()) PermissionNote(ctx)
    }
    Hairline(Modifier.padding(top = 4.dp))

    if (status.phase == LinkPhase.Confirming) {
        ConfirmSheet(
            browser = status.browser ?: WebLink.DEFAULT_BROWSER,
            explainLocalNetwork = ctx.needsLocalNetwork(),
            onCancel = web::decline,
            onConnect = {
                val missing = buildList {
                    if (Build.VERSION.SDK_INT >= 37) add(ACCESS_LOCAL_NETWORK)
                    if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
                }.filterNot { ctx.granted(it) }
                if (missing.isEmpty()) web.accept() else askPermissions.launch(missing.toTypedArray())
            },
        )
    }
}

/** 권한을 거절한 뒤(결정 3): 같은 와이파이에서도 휴대폰 데이터로 이어진다는 안내 + 「권한 켜기」(앱 정보 화면). */
@Composable
private fun PermissionNote(ctx: Context) {
    Row(
        Modifier.padding(horizontal = 24.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .border(1.dp, Cv.colors.hairline, RoundedCornerShape(12.dp)).padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Outlined.Wifi, contentDescription = null, tint = Cv.colors.meta, modifier = Modifier.padding(top = 2.dp).size(18.dp))
        Column(Modifier.weight(1f)) {
            Text("‘주변 기기’ 권한이 없어 같은 와이파이에서도 휴대폰 데이터로 이어져요.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = {
                ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }) { Text("권한 켜기") }
        }
    }
}

/** 「이 브라우저와 연결할까요?」 — 웹이 보낸 이름(예: 「Chrome · macOS」). 권한이 없으면 시스템 창 전에 한 줄로 알린다. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConfirmSheet(browser: String, explainLocalNetwork: Boolean, onCancel: () -> Unit, onConnect: () -> Unit) {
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
                    Text(browser, style = MaterialTheme.typography.titleMedium)
                    Text("방금 찍은 QR", fontSize = 13.sp, color = Cv.colors.meta)
                }
            }
            Text(
                "연결하면 그 브라우저에서 이 휴대폰의 서재를 열고 고칠 수 있어요. 연결하는 동안 휴대폰에서는 읽기만 돼요. 직접 띄운 QR이 아니면 연결하지 마세요.",
                fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (explainLocalNetwork) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).border(1.dp, Cv.colors.hairline, RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Outlined.Wifi, contentDescription = null, tint = Cv.colors.meta, modifier = Modifier.padding(top = 2.dp).size(18.dp))
                    Text(
                        "다음에 Android가 ‘주변 기기’ 권한을 물어요. 허용하면 같은 와이파이에서 바로 이어지고, 거절해도 휴대폰 데이터로 이어져요.",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) { Text("취소") }
                Button(onClick = onConnect, modifier = Modifier.weight(1f)) { Text("연결") }
            }
        }
    }
}

/** Android 17(API 37) 근거리 네트워크 권한. compileSdk 상수 대신 글자로(디버그 매니페스트에 선언). */
private const val ACCESS_LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"
