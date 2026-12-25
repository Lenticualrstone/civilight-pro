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
    /** 표지: 사진(자른 것) 또는 아이콘 + 색. null이면 제목 첫 글자. */
    val cover: Portrait? = null,
    /** 즐겨찾기: 서재 책장 맨 앞, 서재 패널 「즐겨찾기」. */
    val favorite: Boolean = false,
    /**
     * 기본 분류 「사건」이 생기기 전 「분류 추가」로 만든 사용자 「사건」 분류의 문서를 옮길지 이미 물었는지(한 번만 묻는다).
     * null = 아직 묻지 않음(물을 것이 없으면 묻지 않는다).
     */
    val eventMergeAsked: Boolean? = null,
    /**
     * 「인물 대표색 보이기」(프로젝트 설정, 처음 꺼짐 · 시안 19). 켜면 인물 문서의 대표색([WikiPage.accent])을
     * 원고 프로필 테 · 입력란 화자 원 · 화자 목록 · 노드 점에 쓴다.
     */
    val showAccent: Boolean = false,
    /** 「인물 색」(프로젝트 설정): 원고 · 사이드 보기 · 관계도에서 인물을 색으로 가른다. 끄면 모두 회색. */
    val personColor: Boolean = true,
    /** 홈 모래시계 색(프로젝트 설정 › 표지 › 모래시계 색). null = 처음 값(프리셋 ① · 네 칸 모두 자동). */
    val hourglass: HourglassColors? = null,
    /** 프로젝트 홈의 즐겨찾기를 손으로 옮긴 차례(페이지 id). 여기 없는 즐겨찾기는 뒤에 이름순으로 붙는다. */
    val starOrder: List<String> = emptyList(),
)

/**
 * 모래시계 색(탐정 시안 8–9판). 네 칸 = 시계(금속) · 유리 · 액체 · 광원.
 * 칸마다 null = 자동(고른 프리셋이 정함), 값 = 직접 고른 색(ARGB, 파일에는 `"#RRGGBB"`).
 * 화면에서는 쓰지 않는다. 앞 버전의 파일을 잃지 않으려고 읽은 값을 그대로 다시 적는다.
 */
@Serializable
data class HourglassColors(
    /** 고른 프리셋 번호 0–3: ① 한 빛 · ② 여러 빛 · ③ 짙은 유리 · ④ 짙은 시계. 범위 밖이면 0으로 본다. */
    val preset: Int = 0,
    /**
     * 표지 사진에서 뽑아 둔 색(사진을 바꿔도 「그대로 두기」면 옛 색 유지 → 그래서 저장한다).
     * null = 아직 뽑지 않았거나 사진이 없음 → 표지 색 하나로 ①③④.
     */
    val photo: PhotoColors? = null,
    @Serializable(with = HexColorSerializer::class) val metal: Long? = null,
    @Serializable(with = HexColorSerializer::class) val glass: Long? = null,
    @Serializable(with = HexColorSerializer::class) val liquid: Long? = null,
    @Serializable(with = HexColorSerializer::class) val light: Long? = null,
) {
    /** 직접 바꾼 칸이 있는지(고른 견본의 「바뀜」 점 · 「프리셋으로 되돌리기」). */
    val customized: Boolean get() = metal != null || glass != null || liquid != null || light != null

    /** 「프리셋으로 되돌리기」 = 직접 색만 비운다. */
    fun clearCustom(): HourglassColors = copy(metal = null, glass = null, liquid = null, light = null)
}

/**
 * 표지 사진에서 뽑은 색(androidx.palette). [source] = 원천 색(Vibrant, 없으면 Muted, 없으면 가장 많은 색).
 * 나머지 넷은 ② 여러 빛이 칸마다 쓰는 갈래 — 사진에 그 갈래가 없으면 null(그 칸은 원천 색으로 채움).
 */
@Serializable
data class PhotoColors(
    @Serializable(with = HexColorSerializer::class) val source: Long? = null,
    @Serializable(with = HexColorSerializer::class) val darkVibrant: Long? = null,
    @Serializable(with = HexColorSerializer::class) val muted: Long? = null,
    @Serializable(with = HexColorSerializer::class) val vibrant: Long? = null,
    @Serializable(with = HexColorSerializer::class) val lightVibrant: Long? = null,
)

/**
 * 표지 · 프로필 그림 하나. 사진과 아이콘 중 하나.
 * - [image]: 프로젝트 안 경로 `media/<sha256>.webp` (앱에서 자르고 다듬은 결과만 저장).
 * - [icon]: 아이콘 키 ([CategoryIcon]과 같은 이름표) — [image]가 없을 때.
 * - [color]: 아이콘 바탕색 키 ([PortraitColor]) — 테마와 어울리는 절제된 색만.
 */
@Serializable
data class Portrait(
    val image: String? = null,
    val icon: String? = null,
    val color: String? = null,
    /** 프로젝트 표지만: 서재 책장용 3:4 사진(16:9 [image]를 자른 뒤 이어서 자른 것). 없으면 [image]를 가운데로 잘라 보인다. */
    val shelf: String? = null,
)

/** 아이콘 바탕색: 원색 대신 먹 · 옅은 톤만 (「조용한 잉크」). 값은 라이트/다크에서 화면이 정한다. */
object PortraitColor {
    val All = listOf("ink", "violet", "plum", "rose", "amber", "olive", "teal", "slate")
}

/**
 * 위키 분류. 코드가 아니라 데이터(이름 · 아이콘)다.
 * 기본: 인물 · 국가 · 세력 · 장소 · 용어 · 사건(2026-12-09, 시안 16). 「분류 추가」로 종족 · 물건 등을 만든다.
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
        /** 사건: 「때」([WikiPage.time])가 있고, 분류 페이지가 곧 연표. 소속 칸은 「속한 사건」(두 단까지). */
        const val Event = "event"

        /** 조사 노트의 메모(프로젝트 밖 노트 저장소에서만 쓴다). */
        const val Note = "note"

        /** 대표색([WikiPage.accent])을 정할 수 있는 분류. */
        val AccentKinds = setOf(Character, Nation, Faction)

        val Defaults = listOf(
            Category(Character, "인물", CategoryIcon.Person, builtin = true),
            Category(Nation, "국가", CategoryIcon.Flag, builtin = true),
            Category(Faction, "세력", CategoryIcon.Shield, builtin = true),
            Category(Place, "장소", CategoryIcon.Pin, builtin = true),
            Category(Term, "용어", CategoryIcon.Book, builtin = true),
            Category(Event, "사건", CategoryIcon.Event, builtin = true),
        )

        /** 새로 만드는 프로젝트의 차례. 이미 있는 프로젝트는 제 차례를 그대로 둔다. 「국가」는 소속이 쓰므로 맨 뒤에 남긴다. */
        val Starting = listOf(Character, Place, Faction, Term, Event, Nation).map { id -> Defaults.first { it.id == id } }
    }
}

object CategoryIcon {
    const val Person = "person"
    const val Flag = "flag"
    const val Shield = "shield"
    const val Pin = "pin"
    const val Book = "book"
    const val Generic = "label"
    const val Event = "event"
    val All = listOf(Person, Flag, Shield, Pin, Book, Generic, "star", Event, "pets", "diamond")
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
    /** 소속: 국가 또는 세력 문서 id. 분류 페이지에서 이것으로 묶는다. 사건이면 「속한 사건」(큰 사건 id). */
    val affiliation: String? = null,
    val infobox: List<InfoField> = emptyList(),
    /** 형식 1의 섹션. 읽을 때 [blocks]로 옮기고(`PageMigration`) 저장할 때는 비운다. */
    val sections: List<Section> = emptyList(),
    /** 본문(형식 2). 섹션 = [PageBlock.Section] 블록 + 다음 섹션 제목까지의 블록. */
    val blocks: List<PageBlock> = emptyList(),
    val footnotes: List<Footnote> = emptyList(),
    val relations: List<Relation> = emptyList(),
    val archived: Boolean = false,
    val updatedAt: Long = 0,
    /** 프로필(카드 · 대사 아바타): 사진 또는 아이콘 + 색. null이면 이름 첫 글자. */
    val portrait: Portrait? = null,
    /** 보기 모드(위 막대 자물쇠). 잠기면 꾹 눌러 「이 블록 고치기」로만 고친다. 새 문서는 풀림. */
    val locked: Boolean = false,
    /** 즐겨찾기: 분류 목록 맨 앞, 즐겨찾기 화면. 조사 노트의 메모에서는 「맨 위에 고정」. */
    val favorite: Boolean = false,
    /** 사건의 때(저장 이름 `when`). 사건이 아니면 null. 연도가 없으면 연표의 「때 모름」. */
    @SerialName("when") val time: EventTime? = null,
    /** 연표에서 같은 연도 안의 순서(작을수록 위). 끌어서 바꾼다. 없으면 이름 순. */
    val order: Int? = null,
    /** 조사 노트의 메모: 프로젝트로 보낸 기록(복사). 위키 문서에서는 null. */
    val sentTo: SentTo? = null,
    /**
     * 대표색(퍼스널 컬러, 시안 19): 이 문서의 색상 시안지 블록 id. 값이 아니라 블록을 가리켜 색을 고치면 따라간다.
     * 인물 · 국가 · 세력 문서에서만 쓴다([Category.AccentKinds]). 블록이 지워지면 [accentColor]가 null.
     */
    val accent: String? = null,
) {
    /** 대표색 값: [accent]가 가리키는 시안지 블록의 색. 블록이 없거나 시안지가 아니거나 색이 없으면 null. */
    val accentColor: Long?
        get() {
            val id = accent ?: return null
            val b = blocks.firstOrNull { it.id == id } ?: return null
            return if (b.type == PageBlock.Swatch) b.color else null
        }

    /**
     * 원고 테 · 노드 점에 보일 대표색: 대표색을 둘 수 있는 분류([Category.AccentKinds])이고 [accentColor]가 있을 때만.
     * 「인물 대표색 보이기」([ProjectMeta.showAccent])는 쓰는 곳이 따로 본다.
     */
    val shownAccent: Long?
        get() = if (kind in Category.AccentKinds) accentColor else null
}

/**
 * 사건의 때(시안 16). 달 · 일 · 끝 연도 · 사용자 달력은 없다.
 * - [year]: 정수 연도(음수 = 기준 앞, 「전 120년」으로 보인다). null = 때 모름.
 * - [approx]: 「~경」.
 * - [text]: 대신 보일 글(예: 「제국력 312년 봄」, 「298–301년」). 정렬은 늘 [year].
 */
@Serializable
data class EventTime(
    val year: Int? = null,
    val approx: Boolean = false,
    val text: String = "",
)

/** 조사 노트 메모를 프로젝트로 보낸 기록. 메모 위에 「…로 보냄 · 열기」 한 줄. */
@Serializable
data class SentTo(
    val projectId: String,
    val pageId: String,
    val at: Long,
)

/**
 * 위키 본문 블록 하나. 종류마다 쓰는 칸이 다른 평평한 모양(모르는 종류도 읽다가 문서 전체를 잃지 않게).
 * - [text]: 문단 · 제목 · 인용 · 콜아웃 본문, 이미지 캡션. 링크 `[[page:id]]` · `[[page:id|글]]`, 각주 `[^n]`,
 *   서식 `**굵게**` `*기울임*` `~~취소선~~` `||스포일러||`.
 */
@Serializable
data class PageBlock(
    val id: String,
    /** [Paragraph] · [Section] · [Subsection] · [Quote] · [Callout] · [Image] · [Node] · [Link] · [Swatch]. 모르는 값은 문단으로 본다. */
    val type: String = Paragraph,
    val text: String = "",
    /** 섹션 제목 · 콜아웃: 읽을 때 접어 둠. */
    val folded: Boolean = false,
    /** 인용 출처(선택). */
    val source: String? = null,
    /** 콜아웃 종류: [Memo] · [Warn] · [Todo]. */
    val kind: String? = null,
    /** 콜아웃 제목(선택). */
    val title: String? = null,
    /** 이미지: 프로젝트 안 경로 `media/<sha256>.webp`. */
    val image: String? = null,
    /** 노드 창 범위: [ScopePage] · [ScopeNode] · [ScopeView]. */
    val scope: String? = null,
    /** 노드 창: [ScopeNode]면 노드 id, [ScopeView]면 `x,y,zoom`. 링크 줄: 주소. */
    val target: String? = null,
    /** 색상 시안지: 색(ARGB, 파일에는 `"#RRGGBB"`). 못 읽는 값은 null. */
    @Serializable(with = HexColorSerializer::class) val color: Long? = null,
) {
    companion object {
        const val Paragraph = "paragraph"
        const val Section = "section"
        const val Subsection = "subsection"
        const val Quote = "quote"
        const val Callout = "callout"
        const val Image = "image"
        const val Node = "node"
        /** 링크 줄(조사 노트 메모만): [target] = 주소, [text] = 보일 이름(없으면 주소). 붙여 넣은 주소 · 공유로 받은 링크. */
        const val Link = "link"
        /**
         * 색상 시안지(시안 19, 형식 4): [color] = 색, [title] = 색 이름, [text] = 한 줄 메모(링크 · 서식 가능).
         * 색 하나 = 블록 하나. 옛 앱(형식 3까지)은 모르는 종류라 [text](메모)만 문단으로 보인다.
         */
        const val Swatch = "swatch"
        val Types = listOf(Paragraph, Section, Subsection, Quote, Callout, Image, Node, Link, Swatch)
        /** 글을 쓰는 블록(바꾸기로 서로 바꿀 수 있는 것). */
        val TextTypes = listOf(Paragraph, Section, Subsection, Quote, Callout)

        const val Memo = "memo"
        const val Warn = "warn"
        const val Todo = "todo"

        const val ScopePage = "page"
        const val ScopeNode = "node"
        const val ScopeView = "view"
    }

    /** 화면이 쓰는 종류: 모르는 값은 문단. */
    val shownType: String get() = if (type in Types) type else Paragraph
}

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
