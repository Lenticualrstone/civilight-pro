package app.civilight.pro.core.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 지금 이 휴대폰의 서재를 고치는 웹(QR 무선 연결). [browser]는 화면에 그대로 쓰는 이름(「Chrome · macOS」 등). */
data class WebEditor(val browser: String)

/**
 * QR 무선 연결: 웹에서 고치는 동안 휴대폰은 읽기만 한다(artifact research/qr-wireless-edit.md 7절 4번).
 *
 * - 연결 쪽(디버그 빌드의 연결 코드)이 [begin] · [end]로 「잠가 달라」 · 「풀어 달라」고만 한다([wanted]).
 * - 실제 잠금([active])은 앱 화면(Root)이 [settle]로 건다 — 화면을 한 번 내려(쓰던 글을 마저 저장) 다시 그리는 사이에.
 *   그래서 잠그는 순간 쓰던 글이 버려지지 않고, 풀린 뒤에는 웹이 고친 파일을 다시 읽은 화면이 뜬다.
 * - 잠긴 동안 프로젝트 · 조사 노트 · 테마는 휴대폰에서 저장하지 않는다([ProjectStore.readOnly], 서재 만들기 · 지우기 · 가져오기,
 *   테마 불러오기 · 지우기). 앱 설정(`settings.json`)은 휴대폰에만 있는 파일이라 그대로 바꿀 수 있다.
 * - 잠긴 동안의 새 메모(공유로 받은 글 포함)는 기기에만 있는 `files/inbox/`에 두었다가 풀릴 때 메모 저장소로 옮긴다([Inbox]).
 * - 릴리스 빌드에는 [begin]을 부르는 곳이 없어 늘 풀려 있다.
 */
class WebEditLock internal constructor() {
    private val _wanted = MutableStateFlow<WebEditor?>(null)
    private val _active = MutableStateFlow<WebEditor?>(null)

    /** 연결 쪽이 바라는 상태. null = 연결 없음. */
    val wanted: StateFlow<WebEditor?> = _wanted.asStateFlow()

    /** 실제로 걸린 잠금. null이 아니면 휴대폰에서 고치지 않는다. */
    val active: StateFlow<WebEditor?> = _active.asStateFlow()

    /** 지금 잠겨 있는지. */
    val locked: Boolean get() = _active.value != null

    /** 잠금이 걸리거나 풀릴 때, 웹이 파일을 고쳤을 때 — 열린 것을 디스크에서 다시 읽는다(AppContainer가 잇는다). */
    internal var onReread: () -> Unit = {}

    /**
     * 풀기 앞에: 열린 것을 다 다시 읽은 뒤에 넘겨받은 일(풀기)을 부른다(AppContainer가 [ProjectRepository.rereadThen]에 잇는다).
     * 읽기 전에 풀면 웹의 마지막 글을 모르는 화면에서 쓴 글이 그것을 덮는다.
     */
    internal var beforeUnlock: (unlock: () -> Unit) -> Unit = { it() }
    /** 가장 나중에 부른 풀기만 듣는다. */
    private var unlocking = 0

    /** 웹과 이어졌다(데이터 채널이 열림). */
    fun begin(editor: WebEditor) { _wanted.value = editor }

    /** 웹과 끊겼다. */
    fun end() { _wanted.value = null }

    /**
     * [wanted]를 실제 잠금으로 옮긴다. 화면이 쓰던 글을 넘긴 뒤에 부른다. 바뀌었으면 열린 것을 다시 읽는다.
     * 거는 것은 바로, 푸는 것은 웹이 마지막으로 고친 것을 다 읽은 뒤에(그때까지 [active]는 그대로). 그 사이 다시 이어지면 풀지 않는다.
     */
    fun settle() {
        val want = _wanted.value
        if (_active.value == want) return
        if (want == null) {
            val turn = synchronized(this) { ++unlocking }
            beforeUnlock { unlock(turn) }
            return
        }
        val wasLocked = synchronized(this) { locked.also { _active.value = want } }
        if (!wasLocked) onReread()
    }

    private fun unlock(turn: Int) {
        synchronized(this) {
            if (turn != unlocking || _wanted.value != null || !locked) return
            _active.value = null
        }
        onReread()
    }

    /** 웹이 파일을 고쳤다 — 잠긴 동안 열린 화면이 바로 최신을 보이게 다시 읽는다. */
    fun reread() { if (locked) onReread() }
}

/** 잠긴 동안 휴대폰에서 고치려 할 때의 오류(부르는 쪽이 안내 문구로 쓴다). */
class WebEditLockedException : java.io.IOException("웹에서 고치는 중 · 연결을 끊은 뒤 다시 시도")
