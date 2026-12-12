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

    /** 웹과 이어졌다(데이터 채널이 열림). */
    fun begin(editor: WebEditor) { _wanted.value = editor }

    /** 웹과 끊겼다. */
    fun end() { _wanted.value = null }

    /** [wanted]를 실제 잠금으로 옮긴다. 화면이 내려간 사이에 부른다. 바뀌었으면 열린 것을 다시 읽는다. */
    fun settle() {
        val want = _wanted.value
        if (_active.value == want) return
        val wasLocked = _active.value != null
        _active.value = want
        if (wasLocked != (want != null)) onReread()
    }

    /** 웹이 파일을 고쳤다 — 잠긴 동안 열린 화면이 바로 최신을 보이게 다시 읽는다. */
    fun reread() { if (locked) onReread() }
}

/** 잠긴 동안 휴대폰에서 고치려 할 때의 오류(부르는 쪽이 안내 문구로 쓴다). */
class WebEditLockedException : java.io.IOException("웹에서 고치는 중이에요. 연결을 끊으면 휴대폰에서 고칠 수 있어요.")
