package app.civilight.pro.feature.wiki.impl

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.model.SentTo
import app.civilight.pro.core.ui.noteWhen
import app.civilight.pro.core.ui.rememberSentLabel

/*
 * 조사 노트의 메모 본문(시안 17 2부). 위키 문서 편집기를 그대로 쓰되 한 칸:
 * 맨 위 작은 때 한 줄 → (보낸 적 있으면) 「…로 보냄」 한 줄 → 블록(첫 블록 = 제목) → 각주.
 * 머리 · 인포박스 · 관계 · 사건 목록은 그리지 않는다.
 */

private val NoteReadingMax = 680.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun NoteBody(
    env: PageEnv,
    ctx: BlockCtx,
    canEdit: Boolean,
    onOpenSent: (SentTo) -> Unit,
    onCommand: (BlockCommand) -> Unit,
) {
    val p = env.page
    val cs = MaterialTheme.colorScheme
    val lineMargin = with(LocalDensity.current) { 32.dp.toPx() }
    val band = remember(lineMargin) { CursorBandSpec(lineMargin) }
    val sent = rememberSentLabel(p.sentTo)

    CompositionLocalProvider(LocalBringIntoViewSpec provides band) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.widthIn(max = NoteReadingMax).fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 언제 고쳤는지(작게). 저장 상태는 위 막대의 저장 표시가 맡는다.
                noteWhen(p.updatedAt).takeIf { it.isNotEmpty() }?.let {
                    Text(it, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                }
                if (sent != null) Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .background(Cv.colors.subtleContainer, RoundedCornerShape(10.dp))
                        .padding(start = 12.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Send, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(16.dp))
                    Text(
                        sent.text, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    )
                    if (sent.open) TextButton(onClick = { p.sentTo?.let(onOpenSent) }) { Text("열기") }
                }
                BlockList(ctx, canEdit = canEdit, locked = false, onCommand = onCommand)
                Footnotes(env)
                Spacer(Modifier.height(48.dp))
            }
        }
    }
}
