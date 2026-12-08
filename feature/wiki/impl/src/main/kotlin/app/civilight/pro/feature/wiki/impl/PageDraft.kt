package app.civilight.pro.feature.wiki.impl

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.civilight.pro.core.data.ProjectStore
import app.civilight.pro.core.model.WikiPage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 글자 입력은 이만큼 멈추면 저장한다. */
private const val TypingDebounceMs = 400L

/**
 * 문서 한 장의 편집 초안. 화면에서 문서를 바꾸는 길은 이것 하나뿐이다.
 *
 * - 글자 입력([edit] `typing = true`)은 400ms 멈추면 [ProjectStore.updatePage].
 * - 그 밖의 바꿈(행 추가 · 이동 · 지우기, 접기, 분류, 보관)은 바로 저장한다(기다리던 입력도 함께).
 * - 저장소 쪽 문서가 바뀌면 기다리는 저장이 없을 때만 받아들인다
 *   (입력 중인 칸에 옛 글자를 밀어 넣으면 한글 조합이 깨진다).
 * - 지운 문서에 저장하면 파일이 되살아나므로 [kill] 뒤에는 아무것도 쓰지 않는다.
 */
internal class PageDraft(
    initial: WikiPage?,
    private val store: ProjectStore,
    private val scope: CoroutineScope,
) {
    var page by mutableStateOf(initial)
        private set

    /** 아직 저장하지 않은 바꿈이 있는지. */
    var pending = false
        private set
    private var dead = false
    private var job: Job? = null

    /** 저장소의 문서를 받아들인다(기다리는 저장이 없을 때만). */
    fun adopt(p: WikiPage) {
        if (!pending && !dead) page = p
    }

    fun edit(typing: Boolean = false, change: (WikiPage) -> WikiPage) {
        val cur = page ?: return
        if (dead) return
        page = change(cur)
        // 읽기 전용 프로젝트: 화면에서만 바뀐다(접기 등). 저장하지 않는다.
        if (store.readOnly) return
        pending = true
        job?.cancel()
        job = null
        if (typing) {
            job = scope.launch {
                delay(TypingDebounceMs)
                job = null
                save()
            }
        } else save()
    }

    /** 기다리는 저장을 지금 한다(화면을 떠날 때 · 편집을 끝낼 때). */
    fun flush() {
        job?.cancel()
        job = null
        save()
    }

    /**
     * 편집을 끝내거나 화면을 떠날 때: 제목 앞뒤 공백을 지우고(비면 「제목 없음」) 기다리던 저장을 한다.
     * 입력 중 디바운스 저장에서는 하지 않는다(치는 중인 띄어쓰기를 먹지 않게).
     */
    fun finish() {
        val p = page
        val t = p?.title?.trim()?.ifEmpty { "제목 없음" }
        if (p != null && !dead && !store.readOnly && t != p.title) edit { it.copy(title = t!!) } else flush()
    }

    /** 문서를 지웠거나 없어졌다: 더는 저장하지 않는다. */
    fun kill() {
        job?.cancel()
        job = null
        dead = true
        pending = false
    }

    private fun save() {
        if (!pending || dead) return
        val p = page ?: return
        pending = false
        store.updatePage(p)
    }
}
