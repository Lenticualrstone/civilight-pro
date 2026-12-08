package app.civilight.pro.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** 프로젝트(세계관) 한 개. `.cvlt` 안의 `project.json`. */
@Serializable
data class ProjectMeta(
    val id: String,
    val title: String,
    val logline: String = "",
    val createdAt: Long,
    val updatedAt: Long,
    /** 서재 「보관」 탭에 있으면 true. 지우지 않는다. */
    val archived: Boolean = false,
    /** 위키 분류. 기본 5개 + 사용자가 추가한 것. */
    val categories: List<Category> = Category.Defaults,
    /** 「이어 쓰기」가 여는 장. */
    val lastChapterId: String? = null,
    /** 마지막으로 연 시각(서재 정렬 · 이어 쓰기). */
    val openedAt: Long = 0,
)

/**
 * 위키 분류. 코드가 아니라 데이터(이름 · 아이콘)다.
 * 기본: 인물 · 국가 · 세력 · 장소 · 용어. 「분류 추가」로 종족 · 사건 · 물건 등을 만든다.
 */
@Serializable
data class Category(
    val id: String,
    val name: String,
    /** 아이콘 키. [CategoryIcon] 참고. */
    val icon: String = CategoryIcon.Generic,
    val builtin: Boolean = false,
) {
    companion object {
        const val Character = "character"
        const val Nation = "nation"
        const val Faction = "faction"
        const val Place = "place"
        const val Term = "term"

        val Defaults = listOf(
            Category(Character, "인물", CategoryIcon.Person, builtin = true),
            Category(Nation, "국가", CategoryIcon.Flag, builtin = true),
            Category(Faction, "세력", CategoryIcon.Shield, builtin = true),
            Category(Place, "장소", CategoryIcon.Pin, builtin = true),
            Category(Term, "용어", CategoryIcon.Book, builtin = true),
        )
    }
}

object CategoryIcon {
    const val Person = "person"
    const val Flag = "flag"
    const val Shield = "shield"
    const val Pin = "pin"
    const val Book = "book"
    const val Generic = "label"
    val All = listOf(Person, Flag, Shield, Pin, Book, Generic, "star", "event", "pets", "diamond")
}

/** 위키 문서. `pages/<분류>/<id>.json`. */
@Serializable
data class WikiPage(
    val id: String,
    /** 분류 id ([Category.id]). */
    val kind: String,
    val title: String,
    val subtitle: String = "",
    val tags: List<String> = emptyList(),
    /** 소속: 국가 또는 세력 문서 id. 분류 페이지에서 이것으로 묶는다. */
    val affiliation: String? = null,
    val infobox: List<InfoField> = emptyList(),
    val sections: List<Section> = emptyList(),
    val footnotes: List<Footnote> = emptyList(),
    val relations: List<Relation> = emptyList(),
    val archived: Boolean = false,
    val updatedAt: Long = 0,
)

@Serializable
data class InfoField(val label: String, val value: String, val link: String? = null)

@Serializable
data class Section(val heading: String, val body: String = "", val folded: Boolean = false)

@Serializable
data class Footnote(val id: String, val body: String)

/** 문서 사이 관계. [to] = 대상 문서 id, [label] = 「스승」 같은 관계 이름. */
@Serializable
data class Relation(val to: String, val label: String)

/** 원고의 장 하나. `scenarios/<id>/scenario.json`. 블록 순서는 [order]가 정한다. */
@Serializable
data class Chapter(
    val id: String,
    val title: String,
    val order: List<String> = emptyList(),
    /** 이 장에 등장한 화자(인물 문서 id). 화자 전환 목록에 먼저 나온다. */
    val speakers: List<String> = emptyList(),
    val archived: Boolean = false,
    val updatedAt: Long = 0,
    /** 원고 목록에서의 순서. */
    val index: Int = 0,
)

@Serializable
enum class BlockType {
    @SerialName("dialogue") Dialogue,
    @SerialName("direction") Direction,
    @SerialName("scene") Scene,
}

/** 원고 블록 한 개. `blocks.jsonl`의 한 줄. */
@Serializable
data class Block(
    val id: String,
    val type: BlockType,
    /** 대사일 때 화자(인물 문서 id). 없으면 이름 없는 화자. */
    val speaker: String? = null,
    val text: String,
    val ts: Long = 0,
)
