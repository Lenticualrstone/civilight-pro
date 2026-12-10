package app.civilight.pro.feature.wiki.impl

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.designsystem.Hairline
import app.civilight.pro.core.format.WikiText
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.model.WikiPage
import app.civilight.pro.core.ui.childEvents
import app.civilight.pro.core.ui.displayText
import app.civilight.pro.core.ui.eventComparator

/*
 * 사건 문서(시안 16 2 · 4부).
 * - 큰 사건 문서 끝: 「이 사건에 속한 사건」(저장하지 않고 그때그때 모음).
 * - 다른 문서 끝: 「이 문서가 나오는 사건」 — 사건 문서가 인포박스 · 본문 · 관계에서 이 문서를 가리키면 때 순서로 모음.
 * - 잠근 사건 문서(보기 모드)에서는 글이 없는 섹션을 숨긴다.
 */

internal val WikiPage.isEvent get() = kind == Category.Event

/** 이 문서([pageId])를 인포박스 연결 · 본문 링크 · 관계로 가리키는 사건들(때 순서). 사건 자신은 빼고, 보관한 것도 뺀다. */
internal fun eventsMentioning(pageId: String, pages: List<WikiPage>): List<WikiPage> =
    pages.filter { e ->
        e.isEvent && !e.archived && e.id != pageId && (
            e.infobox.any { it.link == pageId } ||
                e.relations.any { it.to == pageId } ||
                e.blocks.any { b -> pageId in WikiText.linkedIds(b.text) }
            )
    }.sortedWith(eventComparator())

/**
 * 잠근 사건 문서에서 숨길 블록 id: 아래에 글이 하나도 없는 섹션 제목과 그 아래 빈 블록.
 * (풀린 문서 · 다른 분류 문서에서는 빈 집합 — 템플릿 섹션을 채우러 들어갈 수 있게.)
 */
internal fun emptyEventSections(page: WikiPage, locked: Boolean): Set<String> {
    if (!page.isEvent || !locked) return emptySet()
    val out = mutableSetOf<String>()
    val all = page.blocks
    all.forEachIndexed { i, b ->
        if (b.shownType != PageBlock.Section) return@forEachIndexed
        val range = headingRange(all, i)
        val body = all.subList(range.first + 1, range.last + 1)
        val empty = body.all { x -> x.shownType != PageBlock.Image && x.shownType != PageBlock.Node && x.text.isBlank() }
        if (empty) { out += b.id; body.forEach { out += it.id } }
    }
    return out
}

/**
 * 빈 문단에 흐리게 보일 템플릿 도움말: 바로 앞 블록이 템플릿 섹션 제목이면 그 도움말.
 * 블록 id → 도움말.
 */
internal fun templateHintsFor(page: WikiPage, hints: Map<String, String>): Map<String, String> {
    if (hints.isEmpty()) return emptyMap()
    val out = mutableMapOf<String, String>()
    page.blocks.forEachIndexed { i, b ->
        if (i == 0 || b.shownType != PageBlock.Paragraph || b.text.isNotEmpty()) return@forEachIndexed
        val prev = page.blocks[i - 1]
        if (prev.shownType == PageBlock.Section) hints[prev.text.trim()]?.let { out[b.id] = it }
    }
    return out
}

/** 큰 사건 문서 끝: 이 사건에 속한 사건(때 순서). 없으면 그리지 않는다. */
@Composable
internal fun EventChildren(env: PageEnv) {
    if (!env.page.isEvent) return
    val kids = childEvents(env.pages, env.page.id)
    if (kids.isEmpty()) return
    EventList(LocalAppCopy.current.subEvents, kids, env)
}

/** 다른 문서 끝: 이 문서가 나오는 사건(때 순서). 없으면 그리지 않는다. */
@Composable
internal fun EventAppearances(env: PageEnv, events: List<WikiPage>) {
    if (env.page.isEvent || events.isEmpty()) return
    EventList(LocalAppCopy.current.relatedEvents, events, env)
}

@Composable
private fun EventList(title: String, events: List<WikiPage>, env: PageEnv) {
    val cs = MaterialTheme.colorScheme
    val copy = LocalAppCopy.current
    Column {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() }.padding(bottom = 4.dp))
        events.forEach { e ->
            Hairline()
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button, onClickLabel = "${e.title} 문서 열기") { env.open(e.id) }
                    .heightIn(min = 48.dp)
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                // 때 = 금(장 번호와 같은 「번호 · 차례」 역할).
                Text(
                    e.time.displayText() ?: copy.timeUnknown,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (e.time?.year != null || e.time?.text?.isNotBlank() == true) Cv.colors.mark else cs.onSurfaceVariant,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(96.dp),
                )
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(e.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (e.subtitle.isNotBlank()) Text(e.subtitle, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
