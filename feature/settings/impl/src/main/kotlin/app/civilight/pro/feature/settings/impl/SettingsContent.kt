package app.civilight.pro.feature.settings.impl

import app.civilight.pro.core.ui.CvAlertDialog
import app.civilight.pro.core.designsystem.CvSegmented
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.brand.AppIconImage
import app.civilight.pro.core.brand.AppIcons
import app.civilight.pro.core.designsystem.BackButton
import app.civilight.pro.core.designsystem.CvTopBar
import app.civilight.pro.core.designsystem.Hairline
import app.civilight.pro.core.designsystem.ListRow
import app.civilight.pro.core.designsystem.SectionLabel
import app.civilight.pro.core.model.DarkMode
import app.civilight.pro.core.model.ThemeTokens
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.LocalWebLinkSlots
import app.civilight.pro.core.ui.WidthAware
import app.civilight.pro.feature.settings.api.AppIconKey
import app.civilight.pro.feature.settings.api.EffectsKey
import app.civilight.pro.feature.settings.api.TermsKey
import kotlinx.coroutines.launch

/** 테마 파일 형식 안내(artifact 저장소 문서). */
private const val THEME_DOC_URL =
    "https://github.com/Lenticualrstone/civilight-pro-artifact/blob/main/docs/04-theme-plugin.md"

/**
 * 설정 화면. 프로젝트 밖이라 사이드 패널이 없고 상단 바 왼쪽은 ←.
 * 고르는 즉시 바뀌고 저장 버튼은 없다(시안 과업 5). 넓은 화면은 가운데 640dp 한 줄.
 */
@Composable
internal fun SettingsContent() {
    val app = LocalAppContainer.current
    val nav = LocalNavigator.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val copy = LocalAppCopy.current

    val settings by app.settings.settings.collectAsState()
    val themes by app.themes.themes.collectAsState()
    val selectedThemeId = remember(settings.themeId, themes) { app.themes.byId(settings.themeId).id }

    // 앱 아이콘 행이 지금 아이콘을 보여 주므로, 여기서도 PackageManager와 맞춘다.
    LaunchedEffect(Unit) { AppIconSwitcher.reconcile(ctx, app.settings) }

    var deleting by remember { mutableStateOf<ThemeTokens?>(null) }
    var showLicenses by rememberSaveable { mutableStateOf(false) }

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult // 고르지 않고 닫음.
        scope.launch {
            runCatching { app.themes.import(uri) }
                .onSuccess { t ->
                    app.settings.setTheme(t.id)
                    snackbar.showSnackbar(copy.say("「${t.nameKo}」 테마를 불러와 적용했어요", "「${t.nameKo}」 테마를 불러와 입혔다."))
                }
                .onFailure { e ->
                    val reason = koreanReason(e, "파일을 읽을 수 없어요")
                    snackbar.showSnackbar(copy.say("테마를 불러오지 못했어요 · $reason", "테마를 불러오지 못했다 · $reason"), duration = SnackbarDuration.Long)
                }
        }
    }

    Scaffold(
        topBar = { CvTopBar("설정", navigation = { BackButton { nav.back() } }) },
        snackbarHost = { SettingsSnackbarHost(snackbar, Modifier.navigationBarsPadding()) },
        contentWindowInsets = WindowInsets(0),
    ) { inner ->
        WidthAware(Modifier.padding(inner).fillMaxSize()) { wide ->
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding(),
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .wrapContentWidth(Alignment.CenterHorizontally)
                        .widthIn(max = 640.dp)
                        .padding(bottom = 24.dp),
                ) {
                    // ── 연결(QR 무선 연결, 디버그 빌드만 — 릴리스는 null이라 아무것도 없음) ──
                    LocalWebLinkSlots.current?.SettingsSection()

                    // ── 밝기 ──
                    SectionLabel("밝기")
                    DarkModeSelector(settings.darkMode) { app.settings.setDarkMode(it) }

                    // ── 테마 ──
                    SectionLabel("테마")
                    ThemeGrid(
                        themes = themes,
                        selectedId = selectedThemeId,
                        columns = if (wide) 3 else 2,
                        onSelect = { app.settings.setTheme(it.id) },
                        onDelete = { deleting = it },
                    )
                    OutlinedButton(
                        onClick = { importer.launch(arrayOf("*/*")) },
                        modifier = Modifier.padding(horizontal = 16.dp).padding(top = 14.dp).fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Outlined.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text("파일에서 테마 불러오기")
                    }
                    Text(
                        copy.say(
                            "선택하면 바로 바뀌어요. 테마 파일(.theme.json)을 불러와 바로 적용할 수도 있어요.",
                            "고르는 즉시 바뀐다. 테마 파일(.theme.json)을 불러와 바로 입힐 수도 있다.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
                    )
                    TextButton(
                        onClick = { if (!openUrl(ctx, THEME_DOC_URL)) scope.launch { snackbar.showSnackbar(copy.say("링크를 열 수 있는 앱이 없어요", "링크를 열 앱이 없군.")) } },
                        modifier = Modifier.padding(horizontal = 4.dp).heightIn(min = 48.dp),
                    ) {
                        Text("테마 파일 만드는 법 보기")
                        Spacer(Modifier.size(4.dp))
                        Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    }

                    Hairline(Modifier.padding(top = 4.dp))
                    val icon = AppIcons.byId(settings.appIcon)
                    ListRow(
                        title = "앱 아이콘",
                        supporting = "${icon.label} · 시작 화면도 함께",
                        icon = Icons.Outlined.Image,
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                AppIconImage(icon.id, Modifier.size(32.dp))
                                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        },
                        onClick = { nav.go(AppIconKey) },
                    )
                    ListRow(
                        title = "용어 · 말투",
                        supporting = "${copy.terminologyName} · ${copy.toneName}",
                        icon = Icons.Outlined.FormatQuote,
                        trailing = { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                        onClick = { nav.go(TermsKey) },
                    )
                    ListRow(
                        title = "화면 효과",
                        supporting = effectsSummary(settings, copy),
                        icon = Icons.Outlined.Visibility,
                        trailing = { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                        onClick = { nav.go(EffectsKey) },
                    )
                    Hairline()

                    // ── 정보 ──
                    SectionLabel("정보")
                    val (appName, version) = remember(ctx) { appNameAndVersion(ctx) }
                    ListRow(title = appName, supporting = "버전 $version", icon = Icons.Outlined.Info)
                    Hairline(Modifier.padding(horizontal = 16.dp))
                    ListRow(
                        title = "오픈소스 라이선스",
                        supporting = "쓰고 있는 라이브러리와 각색한 자료",
                        icon = Icons.Outlined.Description,
                        trailing = { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                        onClick = { showLicenses = true },
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }

    deleting?.let { t ->
        CvAlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(copy.say("「${t.nameKo}」 테마를 삭제할까요?", "「${t.nameKo}」 테마를 지울까?")) },
            text = {
                Text(
                    copy.say(
                        "불러온 테마 파일을 앱에서 삭제해요. 지금 쓰는 테마라면 기본 테마로 바뀌어요. 다시 쓰려면 파일을 다시 불러와야 해요.",
                        "불러온 테마 파일을 앱에서 지운다. 지금 쓰는 테마였다면 기본 테마로 돌아간다. 다시 쓰려면 파일을 다시 불러와야 한다.",
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    if (selectedThemeId == t.id) app.settings.setTheme(app.themes.default.id)
                    scope.launch {
                        runCatching { app.themes.remove(t.id) }
                            .onSuccess { snackbar.showSnackbar(copy.say("「${t.nameKo}」 테마를 삭제했어요", "「${t.nameKo}」 테마를 지웠다.")) }
                            .onFailure { snackbar.showSnackbar(copy.say("테마를 삭제하지 못했어요. 다시 시도해 주세요.", "테마를 지우지 못했다. 다시 해 보자.")) }
                    }
                }) { Text("삭제", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("취소") } },
        )
    }

    if (showLicenses) LicensesDialog { showLicenses = false }
}

/** 밝기: 시스템 · 라이트 · 다크. 누르면 바로 적용. */
@Composable
private fun DarkModeSelector(current: DarkMode, onChange: (DarkMode) -> Unit) {
    val options = listOf(DarkMode.System to "시스템", DarkMode.Light to "라이트", DarkMode.Dark to "다크")
    CvSegmented(
        options.map { it.second }, options.indexOfFirst { it.first == current }, { onChange(options[it].first) },
        Modifier.fillMaxWidth().padding(horizontal = 16.dp), itemHeight = 44.dp,
    )
}

/** 테마 카드 격자. 스크롤 안에 있으므로 Lazy 격자 대신 줄 단위로 그린다. */
@Composable
private fun ThemeGrid(
    themes: List<ThemeTokens>,
    selectedId: String,
    columns: Int,
    onSelect: (ThemeTokens) -> Unit,
    onDelete: (ThemeTokens) -> Unit,
) {
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        themes.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { t ->
                    ThemeCard(
                        theme = t,
                        selected = t.id == selectedId,
                        onSelect = { onSelect(t) },
                        onDelete = if (t.builtin) null else ({ onDelete(t) }),
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

private fun appNameAndVersion(ctx: Context): Pair<String, String> {
    val name = runCatching { ctx.applicationInfo.loadLabel(ctx.packageManager).toString() }.getOrNull()
        ?.takeIf { it.isNotBlank() } ?: "Civilight Pro"
    @Suppress("DEPRECATION")
    val version = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "알 수 없음"
    return name to version
}

/** 웹 링크를 연다(ACTION_VIEW). 열 앱이 없으면 false. */
private fun openUrl(ctx: Context, url: String): Boolean = runCatching {
    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}.isSuccess
