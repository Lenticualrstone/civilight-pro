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
 * - `[[문서 이름]]` / `[[문서 이름|보이는 글]]`: 그 제목의 문서가 있으면 누를 수 있는 링크, 없으면 그냥 글.
 *   링크는 평소엔 남보라 글자 + 밑줄만, 누르거나 가리키거나 초점이 있는 동안에만 옅은 남보라 면.
 * - `[^n]`: 작은 위첨자 번호(남보라). 누르면 각주를 보여 준다. 없는 각주면 회색.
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
    val link = Cv.colors.link
    val pressBg = Cv.colors.linkContainer
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val open by rememberUpdatedState(onOpenPage)
    val note by rememberUpdatedState(onNote)
    val text = remember(body, pages, noteIds, link, pressBg, muted) {
        val rest = SpanStyle(color = link, textDecoration = TextDecoration.Underline)
        val active = rest.copy(background = pressBg)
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
                                styles = TextLinkStyles(style = rest, focusedStyle = active, hoveredStyle = active, pressedStyle = active),
                            ) { open(id) },
                        ) { append(piece.label) }
                    } else append(piece.label)
                }
                is Piece.Note -> {
                    val sup = SpanStyle(fontSize = 0.72.em, baselineShift = BaselineShift.Superscript, fontWeight = FontWeight.SemiBold)
                    if (piece.id in noteIds) {
                        val id = piece.id
                        val noteRest = sup.copy(color = link)
                        val noteActive = noteRest.copy(background = pressBg)
                        withLink(
                            LinkAnnotation.Clickable(
                                tag = "note:$id",
                                styles = TextLinkStyles(style = noteRest, focusedStyle = noteActive, hoveredStyle = noteActive, pressedStyle = noteActive),
                            ) { note(id) },
                        ) { append("[$id]") }
                    } else withStyle(sup.copy(color = muted)) { append("[${piece.id}]") }
                }
            }
        }
    }
    Text(text, style = MaterialTheme.typography.bodyLarge, modifier = modifier)
}
