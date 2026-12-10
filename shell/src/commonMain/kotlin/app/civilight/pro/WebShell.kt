package app.civilight.pro

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Toc
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import app.civilight.pro.core.ui.LocalWebLink
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvMotion
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.navigation.Navigator
import app.civilight.pro.core.navigation.ProjectKey
import app.civilight.pro.core.ui.BackHandler
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.LocalWebDesktop
import app.civilight.pro.core.ui.rememberProjectStore
import app.civilight.pro.feature.scenario.api.ChapterKey
import app.civilight.pro.feature.scenario.api.ManuscriptKey
import app.civilight.pro.feature.settings.api.SettingsKey
import app.civilight.pro.feature.wiki.api.PageKey
import app.civilight.pro.feature.wiki.api.WikiKey

/** 첫 화면이 서재인지(웹). 그러면 앱 패널의 「홈」(모래시계 무대)은 숨긴다 — 서재가 곧 홈이다. */
internal val LocalLibraryLanding = staticCompositionLocalOf { false }

/** 웹 넓은 창에서 화면 본문을 모을 단 너비. 읽고 쓰는 화면은 좁게, 목록 · 설정은 조금 넓게. */
internal enum class WebCol(val max: Dp) { Read(760.dp), Wide(1040.dp) }

/** 웹 넓은 창이면 [content]를 가운데 단([col] 너비 안)에 둔다. 안드로이드 · 좁은 창은 그대로. */
@Composable
internal fun WebColumn(col: WebCol, content: @Composable () -> Unit) {
    if (!LocalWebDesktop.current) { content(); return }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = col.max).fillMaxSize()) { content() }
    }
}

/**
 * 웹의 오른쪽 보조 창: 늘 서 있는 단 대신 오른쪽 위 작은 단추 → 떠 있는 창(사용자 결정, 비대칭).
 * 담는 것은 이미 있는 자료만: 장 목차(원고) · 인물 문서. 누르면 그 장 · 문서로 간다. Esc · 바깥의 ✕로 닫힌다.
 */
@Composable
internal fun FloatingAux(key: ProjectKey, navigator: Navigator, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    val store = rememberProjectStore(key.projectId)
    val chapters by store.chapters.collectAsState()
    val pages by store.pages.collectAsState()
    val copy = LocalAppCopy.current
    val c = Cv.colors
    val current = navigator.current
    if (open) BackHandler { open = false }

    Column(modifier.padding(top = 72.dp, end = 16.dp), horizontalAlignment = Alignment.End) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shadowElevation = 3.dp,
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClickLabel = if (open) "보조 창 닫기" else "보조 창 열기") { open = !open },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(if (open) Icons.Outlined.Close else Icons.Outlined.Toc, if (open) "보조 창 닫기" else "보조 창: 장 목차 · 인물", Modifier.size(20.dp))
            }
        }
        AnimatedVisibility(
            visible = open,
            enter = if (Cv.reducedMotion) fadeIn(tween(0)) else fadeIn(tween(CvMotion.Short)) + scaleIn(tween(CvMotion.Short), initialScale = 0.96f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0f)),
            exit = if (Cv.reducedMotion) fadeOut(tween(0)) else fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.96f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0f)),
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                shadowElevation = 10.dp,
                modifier = Modifier.padding(top = 8.dp).width(280.dp).heightIn(max = 520.dp)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp)),
            ) {
                val live = chapters.filter { !it.archived }.sortedBy { it.index }
                val people = pages.filter { !it.archived && it.kind == Category.Character }.sortedBy { it.title }
                LazyColumn(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    item { AuxLabel("장 목차") }
                    if (live.isEmpty()) item { AuxEmpty("아직 장이 없어요") }
                    itemsIndexed(live, key = { _, ch -> "c" + ch.id }) { i, ch ->
                        AuxRow("${i + 1}", ch.title, selected = (current as? ChapterKey)?.chapterId == ch.id) {
                            navigator.switchTo(ManuscriptKey(key.projectId)); navigator.go(ChapterKey(key.projectId, ch.id))
                        }
                    }
                    item { HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant) }
                    item { AuxLabel("인물") }
                    if (people.isEmpty()) item { AuxEmpty("${copy.wiki}에 인물 문서가 없어요") }
                    items(people, key = { "p" + it.id }) { p ->
                        AuxRow(p.title.take(1), p.title, selected = (current as? PageKey)?.pageId == p.id, subtitle = p.subtitle) {
                            navigator.switchTo(WikiKey(key.projectId)); navigator.go(PageKey(key.projectId, p.id))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AuxLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = Cv.colors.subtle, modifier = Modifier.padding(start = 16.dp, top = 6.dp, bottom = 4.dp))
}

@Composable
private fun AuxEmpty(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = Cv.colors.subtle, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
}

@Composable
private fun AuxRow(mark: String, title: String, selected: Boolean, subtitle: String = "", onClick: () -> Unit) {
    val c = Cv.colors
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f) else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(mark, style = MaterialTheme.typography.labelMedium, color = if (selected) c.accent else c.subtle, modifier = Modifier.width(20.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.subtle, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * 사이드바 맨 아래 계정 자리(웹). 지금은 로그인 전 상태만: 저장 위치(이 브라우저) · 동기화 꺼짐 · 설정.
 * Google 로그인 단추는 사용자가 OAuth 클라이언트를 만든 뒤에 넣는다(그 전에는 누를 수 없는 단추를 두지 않는다).
 */
@Composable
internal fun AccountCorner(navigator: Navigator, onNavigated: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val onBand = Cv.colors.onBand
    val link = LocalWebLink.current
    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(role = Role.Button, onClickLabel = "연결 메뉴") { menu = true }
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier.size(28.dp).clip(CircleShape).border(1.dp, onBand.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (link != null) Box(Modifier.size(8.dp).clip(CircleShape).background(Cv.colors.linkOnBand))
                else Icon(Icons.Outlined.Storage, null, Modifier.size(15.dp), tint = Cv.colors.subtleOnBand)
            }
            Column(Modifier.weight(1f)) {
                Text(link?.device ?: "이 브라우저", style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                Text(link?.status ?: "이 브라우저에만 저장", style = MaterialTheme.typography.bodySmall, color = Cv.colors.subtleOnBand, maxLines = 1)
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.width(300.dp)) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Outlined.Storage, null, Modifier.size(18.dp).padding(top = 2.dp), tint = Cv.colors.subtle)
                    Column {
                        if (link != null) {
                            Text("원본: 휴대폰", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                when (link.lan) { true -> "같은 와이파이로 바로 이어졌어요. "; false -> "공유기를 넘어 바로 이어졌어요. "; null -> "" } +
                                    "이 브라우저에는 남기지 않아요.",
                                style = MaterialTheme.typography.bodySmall, color = Cv.colors.subtle,
                            )
                        } else {
                            Text("저장 위치: 이 브라우저", style = MaterialTheme.typography.bodyMedium)
                            Text("서버로 보내지 않아요. 사이트 데이터를 지우면 함께 지워져요.", style = MaterialTheme.typography.bodySmall, color = Cv.colors.subtle)
                        }
                    }
                }
            }
            if (link != null) {
                if (link.vaultOpen) {
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text("기밀 서고 지금 잠그기") },
                        leadingIcon = { Icon(Icons.Outlined.Lock, null, Modifier.size(18.dp), tint = Cv.colors.mark) },
                        onClick = { menu = false; link.lockVault() },
                    )
                }
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(if (link.busy) "휴대폰에 보내는 중이라 아직 끊을 수 없어요" else "연결 끊기") },
                    leadingIcon = { Icon(Icons.Outlined.LinkOff, null, Modifier.size(18.dp)) },
                    enabled = !link.busy,
                    onClick = { menu = false; link.disconnect() },
                )
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
            androidx.compose.material3.DropdownMenuItem(
                text = { Text("설정") },
                leadingIcon = { Icon(Icons.Outlined.Settings, null, Modifier.size(18.dp)) },
                onClick = { menu = false; navigator.go(SettingsKey); onNavigated() },
            )
        }
    }
}
