package app.civilight.pro.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.SentTo
import kotlinx.coroutines.launch

/*
 * 조사 노트(시안 17)의 공용 조각: 프로젝트로 보내기 시트, 「…로 보냄」 한 줄.
 * 조사 노트 목록(home)과 메모 편집기(wiki)가 함께 쓴다.
 */

/** 메모 목록 · 머리의 짧은 때: 방금 · 오늘 14:20 · 어제 · 12월 5일 · 2025년 12월 5일. */
fun noteWhen(at: Long, now: Long = System.currentTimeMillis()): String {
    if (at <= 0) return ""
    val zone = java.time.ZoneId.systemDefault()
    val t = java.time.Instant.ofEpochMilli(at).atZone(zone)
    val n = java.time.Instant.ofEpochMilli(now).atZone(zone)
    val days = java.time.temporal.ChronoUnit.DAYS.between(t.toLocalDate(), n.toLocalDate())
    return when {
        now - at < 60_000 -> "방금"
        days == 0L -> "오늘 %d:%02d".format(t.hour, t.minute)
        days == 1L -> "어제"
        t.year == n.year -> "${t.monthValue}월 ${t.dayOfMonth}일"
        else -> "${t.year}년 ${t.monthValue}월 ${t.dayOfMonth}일"
    }
}

/**
 * 「…로 보냄」 한 줄에 보일 것. 보낸 프로젝트가 가려졌거나 지워졌거나 그 문서가 없으면
 * 프로젝트 이름 · 열기를 보이지 않는다(가린 프로젝트가 조사 노트에서 드러나지 않게).
 * [open]이 false면 열 수 없음.
 */
class SentLabel(val text: String, val open: Boolean)

@Composable
fun rememberSentLabel(sent: SentTo?): SentLabel? {
    sent ?: return null
    val app = LocalAppContainer.current
    val copy = LocalAppCopy.current
    val settings by app.settings.settings.collectAsState()
    val projects by app.projects.projects.collectAsState()
    val hidden = sent.projectId in settings.hiddenProjects
    val meta = if (hidden) null else projects.firstOrNull { it.id == sent.projectId }
    val store = remember(meta?.id) { meta?.let { app.projects.open(it.id) } }
    val pages = store?.pages?.collectAsState()?.value
    val page = pages?.firstOrNull { it.id == sent.pageId }
    val day = noteWhen(sent.at)
    return if (meta != null && page != null) {
        val kind = meta.categories.firstOrNull { it.id == page.kind }?.name ?: copy.wiki
        SentLabel("「${meta.title}」 $kind 문서로 보냄 · $day", open = true)
    } else SentLabel("${copy.project.ro()} 보냄 · $day", open = false)
}

/**
 * 프로젝트로 보내기(시안 17 4부): 프로젝트 고르기 → 무엇으로 넣을지(분류 캡슐) → 보내기. 복사 — 메모는 남는다.
 * 고를 수 있는 프로젝트: 보관 · 가림 · 읽기 전용이 아닌 것. [onSent]에 (프로젝트 id, 새 문서 id).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SendNoteSheet(noteId: String, noteTitle: String, onDismiss: () -> Unit, onSent: (projectId: String, pageId: String) -> Unit) {
    val app = LocalAppContainer.current
    val copy = LocalAppCopy.current
    val settings by app.settings.settings.collectAsState()
    val all by app.projects.projects.collectAsState()
    val projects = remember(all, settings.hiddenProjects) {
        all.filter { !it.archived && it.id !in settings.hiddenProjects && !app.projects.isReadOnly(it.id) }
    }
    var pick by rememberSaveable { mutableStateOf<String?>(null) }
    var kind by rememberSaveable { mutableStateOf(Category.Term) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val selected = projects.firstOrNull { it.id == pick } ?: projects.firstOrNull()
    val categories = selected?.categories.orEmpty()
    val cs = MaterialTheme.colorScheme

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), contentWindowInsets = { WindowInsets(0) }) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("${copy.project.ro()} 보내기", style = MaterialTheme.typography.titleLarge)
            if (projects.isEmpty()) {
                Text(
                    copy.say(
                        "보낼 수 있는 ${copy.project.iGa()} 없어요. ${copy.library}에서 ${copy.project.eulReul()} 먼저 만드세요.",
                        "보낼 ${copy.project.iGa()} 없군. ${copy.library}에서 먼저 하나 만들어 보자.",
                    ),
                    style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("닫기") }
                return@Column
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                projects.forEach { p ->
                    val on = p.id == selected?.id
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .background(if (on) Cv.colors.accentContainer else cs.surface, RoundedCornerShape(12.dp))
                            .clickable(role = Role.RadioButton, onClickLabel = "${p.title} 선택") {
                                // 다른 프로젝트에는 선택한 사용자 분류가 없을 수 있어 기본(용어)으로 되돌린다.
                                if (pick != p.id) kind = Category.Term
                                pick = p.id
                            }
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            Modifier.size(width = 28.dp, height = 36.dp).background(cs.surfaceContainerHighest, RoundedCornerShape(4.dp)),
                            contentAlignment = Alignment.Center,
                        ) { Text(p.title.take(1), style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant) }
                        Text(p.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        if (on) Icon(Icons.Outlined.Check, null)
                    }
                }
            }
            Text(copy.say("어떤 분류로 보낼까요?", "어떤 분류로 보낼까?"), style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
            KindCapsule(categories = categories, allowChapter = false, selected = kind, onSelect = { kind = it }, onAddCategory = null)
            val kindName = categories.firstOrNull { it.id == kind }?.name ?: "문서"
            Text(
                copy.say(
                    "${"「$noteTitle」".iGa()} 그 ${copy.project}의 $kindName 문서로 복사돼요. ${copy.notes}의 ${copy.memo.eunNeun()} 그대로 남아요.",
                    "${"「$noteTitle」".iGa()} 그 ${copy.project}의 $kindName 문서로 복사된다. ${copy.notes}의 ${copy.memo.eunNeun()} 그대로 남는다.",
                ),
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
            )
            if (failed) Text(copy.say("보내지 못했어요. 다시 시도해 주세요.", "보내지 못했다. 다시 해 보자."), style = MaterialTheme.typography.bodySmall, color = cs.error)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("취소") }
                Button(
                    enabled = !busy && selected != null,
                    onClick = {
                        val target = selected ?: return@Button
                        val sendKind = kind.takeIf { id -> categories.any { it.id == id } || Category.Defaults.any { it.id == id } } ?: Category.Term
                        busy = true
                        failed = false
                        scope.launch {
                            val id = runCatching { app.projects.sendNote(noteId, target.id, sendKind) }.getOrNull()
                            busy = false
                            if (id != null) onSent(target.id, id) else failed = true
                        }
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { Text("보내기") }
            }
        }
    }
}
