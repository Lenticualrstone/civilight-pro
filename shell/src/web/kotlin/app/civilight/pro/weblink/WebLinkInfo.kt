package app.civilight.pro.weblink

import androidx.compose.runtime.staticCompositionLocalOf

/** 휴대폰과 이어진 상태. 웹 앱(`:web`)이 채운다. 값은 상태로 읽히므로 바뀌면 다시 그려진다. */
interface WebLinkInfo {
    /** 연결된 휴대폰 이름. */
    val device: String
    /** 저장 상태 한 줄. */
    val status: String
    /** 휴대폰이 아직 받았다고 하지 않은 바꿈이 있는지(있으면 끊기를 막는다). */
    val busy: Boolean
    /** 휴대폰이 받지 않아 이 창에만 남은 바꿈이 있는지(기다려도 줄지 않는다). */
    val stuck: Boolean
    /** 이 창에만 있는 파일의 수: 가는 중인 것과 [stuck]한 것. */
    val unreached: Int
    /** 같은 와이파이로 직접 이어졌는지(모르면 null). */
    val lan: Boolean?
    /** 숨긴 프로젝트가 휴대폰에서 웹에도 열려 있는지. */
    val vaultOpen: Boolean
    /** 쓰던 글을 모두 파일로 적는 일. 이어진 동안 앱의 뿌리가 단다 — 저절로 끊겼을 때도 이것부터 부른다. */
    var settle: (suspend () -> Unit)?
    /** 원고에 넣지 않은 글이 입력 칸에 남아 있는지. 그런 글은 휴대폰으로 가지 않는다. [settle] 뒤에 본다. */
    val drafting: Boolean
    fun disconnect()
    /** 이 휴대폰이 이 컴퓨터를 기억하는지(다음부터 스캔 없이 이어짐). */
    val kept: Boolean
    /** 기억을 지운다. 휴대폰에서도 지워지고, 연결은 그대로 둔다. */
    fun forget()
    fun lockVault()
    /** 지금 숨긴 프로젝트를 보고 있는지. 잠길 때 안내를 띄울지 정한다. */
    fun viewingVault(on: Boolean)
    /** 숨긴 프로젝트가 다시 잠기기까지 남은 시간(ms). 닫혀 있으면 0. */
    val vaultLeftMs: Long
    /** 보던 중에 잠겼음을 아직 알리지 않았는지. 알린 뒤 [lockedSeen]. */
    val lockedNotice: Boolean
    fun lockedSeen()
    /** 다시 이은 뒤 알릴 것. 알린 뒤 [noticeSeen]. */
    val notice: LinkNotice?
    fun noticeSeen()
}

/** 끊긴 사이의 글을 휴대폰에 옮기며 생긴 일. */
sealed interface LinkNotice {
    /** 휴대폰에서도 같은 글을 고쳤다: 웹의 것을 [titles]로 따로 두었다. */
    data class Copied(val titles: List<String>) : LinkNotice
    /** 갈 곳이 휴대폰에 보이지 않는다(숨긴 프로젝트 …): 파일 [count]개를 이 창이 쥐고 있다. */
    data class Held(val count: Int) : LinkNotice
}

val LocalWebLink = staticCompositionLocalOf<WebLinkInfo?> { null }
