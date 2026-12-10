package app.civilight.pro.feature.home.impl

import app.civilight.pro.core.data.AppContainer
import app.civilight.pro.core.model.BlockType
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.Footnote
import app.civilight.pro.core.model.InfoField
import app.civilight.pro.core.model.ProjectMeta
import app.civilight.pro.core.model.Relation
import app.civilight.pro.core.format.WikiText
import app.civilight.pro.core.model.Ids
import app.civilight.pro.core.model.PageBlock
import app.civilight.pro.core.model.WikiPage

/**
 * 「예시 세계 만들기」: 처음 쓰는 사람이 둘러볼 작은 프로젝트 「유리등 항로」.
 * 저장소 공개 함수(ProjectRepository.create + ProjectStore 바꾸는 함수)만 쓴다. 파일을 직접 만지지 않는다.
 */
internal suspend fun createSampleWorld(app: AppContainer): ProjectMeta {
    val meta = app.projects.create("유리등 항로", "안개 바다를 건너는 등대선의 견습 항해사 이야기.")
    val store = app.projects.open(meta.id)
    // 읽기를 마치기 전에 바꾸면 읽은 내용이 덮어쓴다. 먼저 기다린다.
    store.awaitLoaded()

    fun sec(t: String) = PageBlock(Ids.pageBlock(), PageBlock.Section, t)
    fun para(t: String) = PageBlock(Ids.pageBlock(), PageBlock.Paragraph, t)
    fun link(p: WikiPage) = WikiText.linkToken(p.id)

    fun page(kind: String, title: String, subtitle: String, body: String, affiliation: String? = null): WikiPage {
        val p = store.createPage(kind, title, affiliation)
        val filled = p.copy(subtitle = subtitle, blocks = listOf(sec("개요"), para(body)))
        store.updatePage(filled)
        return filled
    }

    // 국가 · 세력
    val north = page(Category.Nation, "북해 연합", "북항이 속한 나라", "북쪽 바다의 항구 도시들이 모여 만든 연합. 등대선 항로를 함께 지킨다.")
    val salt = page(Category.Nation, "소금 공국", "소금등대를 다스린다", "항로 끝 소금등대를 다스리는 작은 공국.")
    val guild = page(Category.Faction, "등불조합", "등을 지키는 사람들", "유리등을 굽고 지키는 조합. 견습 항해사도 여기에 속한다.", affiliation = north.id)
    val smugglers = page(Category.Faction, "밀수선단", "안개 속 항로를 판다", "어느 나라에도 속하지 않는 선단. 안개해의 숨은 물길을 안다.")

    // 인물
    val haneui = page(Category.Character, "하늬", "견습 항해사", "등대선 「여름별」의 견습 항해사. 안개 속 목소리를 처음 들은 사람.", affiliation = guild.id)
    val mujin = page(Category.Character, "무진", "「여름별」 선장", "말수가 적은 선장. 안개 속 목소리에 대답하지 말라고 가르친다.", affiliation = north.id)
    val miru = page(Category.Character, "미르", "소금등대 주인", "항로 끝에서 등을 지키는 사람.", affiliation = salt.id)
    val raon = page(Category.Character, "라온", "밀수선 선장", "안개해의 숨은 물길로 물건을 나른다.", affiliation = smugglers.id)

    // 장소 · 용어
    val port = page(Category.Place, "북항", "이야기가 시작되는 항구", "북해 연합의 큰 항구. 등대선 「여름별」이 여기서 떠난다.", affiliation = north.id)
    val fog = page(Category.Place, "안개해", "지도가 통하지 않는 바다", "늘 안개가 덮인 바다. 유리등 없이는 길을 잃는다.")
    val lamp = page(Category.Term, "유리등", "기억을 태우는 등", "기억을 조금씩 태워 안개를 밝히는 등. 꺼지면 배는 길을 잃는다.")
    val echo = page(Category.Term, "잔향", "대답하면 안 되는 목소리", "안개 속에서 이름을 부르는 목소리. 대답하면 발자국이 남는다.")

    // 관계
    // 하늬 문서는 인포박스 · 본문 링크 · 각주를 모두 보여 주는 예시로 채운다.
    store.updatePage(
        haneui.copy(
            tags = listOf("주인공", "여름별"),
            infobox = listOf(InfoField("나이", "17"), InfoField("배", "등대선 「여름별」"), InfoField("고향", port.title, link = port.id)),
            blocks = listOf(
                sec("개요"),
                para("등대선 「여름별」의 **견습 항해사**. 안개 속 목소리를 처음 들은 사람."),
                sec("이야기"),
                para("${link(port)}에서 자라 열넷에 ${link(guild)}에 들어갔다. 어머니가 ${link(fog)}에서 사라진 뒤로 ${link(lamp)}을 혼자 지킨다.[^1]"),
                PageBlock(Ids.pageBlock(), PageBlock.Quote, "대답하지 마. 이름을 부르는 건 바다가 아니야.", source = "무진"),
                PageBlock(Ids.pageBlock(), PageBlock.Subsection, "잔향"),
                para("하늬가 들은 목소리는 ${link(echo)}이다. ||그 목소리는 어머니의 것이다.||"),
                PageBlock(Ids.pageBlock(), PageBlock.Callout, "2장에서 하늬가 잔향에 대답하는지 정하기.", kind = PageBlock.Todo, title = "미정"),
            ),
            footnotes = listOf(Footnote("1", "어머니의 목소리가 잔향으로 들린다는 것은 하늬만 안다.")),
            relations = listOf(Relation(mujin.id, "스승"), Relation(port.id, "고향")),
        ),
    )
    store.updatePage(mujin.copy(relations = listOf(Relation(haneui.id, "제자"))))
    store.updatePage(guild.copy(relations = listOf(Relation(lamp.id, "지키는 것"))))
    store.updatePage(raon.copy(relations = listOf(Relation(miru.id, "거래 상대"))))

    // 원고: 새로 만든 프로젝트에 들어 있는 빈 「1장」 대신, 블록을 채운 장을 만든다.
    // (만든 장은 블록 흐름이 바로 준비되어, 디스크 읽기와 엇갈리지 않는다.)
    val emptyFirst = store.chapters.value.map { it.id }
    val ch = store.createChapter("1장 · 첫 번째 등")
    store.addBlock(ch.id, BlockType.Scene, "선실 복도. 젖은 발자국이 하늬의 방 앞에서 끊겨 있다.")
    store.addBlock(ch.id, BlockType.Dialogue, "그러니까 더더욱 대답하지 마. [[유리등]]이 꺼지면 우리도 길을 잃는다.", speaker = mujin.id)
    store.addBlock(ch.id, BlockType.Direction, "하늬, 발자국을 따라 무릎을 꿇는다.")
    store.addBlock(ch.id, BlockType.Dialogue, "이건… 제 발자국이 아니에요.", speaker = haneui.id)
    emptyFirst.forEach { store.deleteChapter(it) }
    store.reorderChapters(listOf(ch.id))
    // 이어 쓰기가 이 장을 열도록.
    store.updateMeta { it.copy(lastChapterId = ch.id) }
    return store.meta.value ?: meta
}
