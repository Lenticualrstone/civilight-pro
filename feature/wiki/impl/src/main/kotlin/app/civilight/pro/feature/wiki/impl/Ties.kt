package app.civilight.pro.feature.wiki.impl

import app.civilight.pro.core.data.BacklinkPage
import app.civilight.pro.core.model.Relation
import app.civilight.pro.core.model.WikiPage

/*
 * 관계의 규칙. 관계는 적은 쪽 페이지에 한 방향으로 남고(`relations`), 「서로」는 두 페이지가 같은 이름을 하나씩 가진 것이다.
 * 관계도의 연결선도 같은 자료를 보므로 여기서 고치면 관계도에도 그대로 보인다.
 */

/** 이 페이지에서 본 방향. */
internal enum class Way { Out, In, Both }

/** 이 페이지의 관계 하나: 상대 · 이름 · 방향. */
internal data class Tie(val page: WikiPage, val label: String, val way: Way)

/** 이쪽이 적은 것 먼저(적은 차례대로), 그다음 상대만 이쪽을 적어 둔 것(이름순). 지워진 상대는 뺀다. */
internal fun tiesOf(p: WikiPage, pages: List<WikiPage>): List<Tie> {
    val byId = pages.associateBy { it.id }
    val back = pages.filter { it.id != p.id }.flatMap { o -> o.relations.filter { it.to == p.id }.map { Tie(o, it.label, Way.In) } }
    val mine = p.relations.distinct().mapNotNull { r ->
        byId[r.to]?.let { o -> Tie(o, r.label, if (back.any { it.page.id == o.id && it.label == r.label }) Way.Both else Way.Out) }
    }
    val theirs = back.filterNot { b -> b.page.archived || mine.any { it.page.id == b.page.id && it.label == b.label } }.distinctBy { it.page.id to it.label }.sortedBy { it.page.title }
    return mine + theirs
}

/** 백링크에 남길 페이지. 위의 관계([tied])와 하위 사건([below])에 이미 보인 까닭은 빼고, 남은 까닭이 없으면 줄도 뺀다. */
internal fun otherLinks(pages: List<BacklinkPage>, tied: Set<String>, below: Set<String>): List<BacklinkPage> = pages.mapNotNull { b ->
    val where = b.where.split(" · ").filterNot { (it == "관계" && b.page.id in tied) || (it !in InPage && b.page.id in below) }
    if (where.isEmpty()) null else BacklinkPage(b.page, where.joinToString(" · "))
}

private val InPage = setOf("본문", "각주", "속성", "관계")

private fun WikiPage.with(r: Relation): WikiPage = if (r in relations) this else copy(relations = relations + r)
private fun WikiPage.without(r: Relation): WikiPage = if (r in relations) copy(relations = relations - setOf(r)) else this

/** 두 페이지를 잇는다. 이미 같은 관계가 있으면 다시 적지 않는다. 돌려주는 것: (이 페이지, 상대). */
internal fun tie(p: WikiPage, other: WikiPage, label: String, way: Way): Pair<WikiPage, WikiPage> = Pair(
    if (way != Way.In) p.with(Relation(other.id, label)) else p,
    if (way != Way.Out) other.with(Relation(p.id, label)) else other,
)

/** 이 관계를 양쪽에서 뺀다. 두 페이지 사이의 다른 관계는 그대로. */
internal fun untie(p: WikiPage, other: WikiPage, label: String): Pair<WikiPage, WikiPage> =
    p.without(Relation(other.id, label)) to other.without(Relation(p.id, label))

/** 이름이나 방향을 바꾼다. 적힌 자리(차례)는 그대로 둔다. */
internal fun retie(p: WikiPage, other: WikiPage, old: String, label: String, way: Way): Pair<WikiPage, WikiPage> {
    fun WikiPage.swap(to: String, keep: Boolean): WikiPage {
        val was = Relation(to, old)
        val now = Relation(to, label)
        return when {
            !keep -> without(was)
            was !in relations -> with(now)
            now != was && now in relations -> without(was)
            else -> copy(relations = relations.map { if (it == was) now else it }.distinct())
        }
    }
    return p.swap(other.id, way != Way.In) to other.swap(p.id, way != Way.Out)
}
