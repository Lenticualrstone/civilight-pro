package app.civilight.pro.feature.wiki.impl

import app.civilight.pro.core.designsystem.Cv
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import app.civilight.pro.core.model.WikiPage

/**
 * 섹션 본문 읽기 모드.
 * - `[[문서 이름]]` / `[[문서 이름|보이는 글]]`: 그 제목의 문서가 있으면 누를 수 있는 링크(바이올렛), 없으면 그냥 글.
 * - `[^n]`: 작은 위첨자 번호(바이올렛). 누르면 각주를 보여 준다. 없는 각주면 회색.
 */
@Composable
internal fun RichBody(
    body: String,
    pages: List<WikiPage>,
    noteIds: Set<String>,
    onOpenPage: (String) -> Unit,
    onNote: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val primary = Cv.colors.accent
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val open by rememberUpdatedState(onOpenPage)
    val note by rememberUpdatedState(onNote)
    val text = remember(body, pages, noteIds, primary, muted) {
        buildAnnotatedString {
            for (piece in parseBody(body)) when (piece) {
                is Piece.Plain -> append(piece.text)
                is Piece.Link -> {
                    val target = resolveTitle(piece.target, pages)
                    if (target != null) {
                        val id = target.id
                        withLink(
                            LinkAnnotation.Clickable(
                                tag = "page:$id",
                                styles = TextLinkStyles(SpanStyle(color = primary, textDecoration = TextDecoration.Underline)),
                            ) { open(id) },
                        ) { append(piece.label) }
                    } else append(piece.label)
                }
                is Piece.Note -> {
                    val sup = SpanStyle(fontSize = 0.72.em, baselineShift = BaselineShift.Superscript, fontWeight = FontWeight.SemiBold)
                    if (piece.id in noteIds) {
                        val id = piece.id
                        withLink(
                            LinkAnnotation.Clickable(tag = "note:$id", styles = TextLinkStyles(sup.copy(color = primary))) { note(id) },
                        ) { append("[$id]") }
                    } else withStyle(sup.copy(color = muted)) { append("[${piece.id}]") }
                }
            }
        }
    }
    Text(text, style = MaterialTheme.typography.bodyLarge, modifier = modifier)
}
