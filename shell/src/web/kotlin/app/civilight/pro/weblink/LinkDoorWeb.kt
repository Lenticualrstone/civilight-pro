package app.civilight.pro.weblink

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvSheet
import app.civilight.pro.core.designsystem.FillCard
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.LocalConfirm
import app.civilight.pro.core.designsystem.RowAction
import app.civilight.pro.core.designsystem.RowIcon
import app.civilight.pro.core.designsystem.SecondaryButton
import app.civilight.pro.core.navigation.LocalNavigator
import app.civilight.pro.core.navigation.ProjectKey
import app.civilight.pro.core.ui.LinkDoor
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.LocalFlusher
import app.civilight.pro.feature.home.api.HomeKey
import app.civilight.pro.feature.home.api.SearchKey
import kotlinx.coroutines.flow.first

/** 앱의 `weblink/LinkDoor.kt` 짝: 웹에서는 이어진 휴대폰을 보이고 끊는 문이다. 떠 있는 막대는 없다. */
@Stable
internal class AppLinkDoor(private val link: WebLinkInfo?) : LinkDoor {
    private var open by mutableStateOf(false)
    /** 「연결 끊기」를 눌렀는지. 쓰던 글을 다 보낸 뒤에 끊는다. 그 전에 시트를 닫으면 그만둔다. */
    private var leaving by mutableStateOf(false)
    /** 이 창에만 있는 글이 사라져도 끊겠다고 했는지. */
    private var sure = false

    override val title: String get() = "휴대폰 연결"
    override val label: String? get() = link?.let { if (it.busy) "보내는 중" else if (it.stuck) "보내지 못함" else "연결됨" }
    override val live: Boolean get() = link != null
    /** 종이 아래에 비울 자리와 판이 떠 있는지: 앱의 연결 막대에만 있다. */
    val room: Dp = 0.dp
    val up: Boolean = false

    override fun start() { open = true }
    override fun disconnect() { leaving = true }

    @Composable
    override fun Settings() = Panel()

    /** 이어진 휴대폰 · 방법 · 숨긴 프로젝트, 그리고 「연결 끊기」. 설정과 시트가 같은 것을 보인다. */
    @Composable
    private fun Panel() {
        val link = link ?: return
        // 지운 뒤에도 줄은 그 자리에 둔다. 아래의 버튼이 손 밑에서 올라오지 않게.
        var kept by remember { mutableStateOf(link.kept) }
        if (link.kept) kept = true
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(if (Cv.frame.wide) 20.dp else 16.dp)) {
            FillCard {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Line(Ic.Globe, link.device, link.status)
                    Line(Ic.Link, "연결 방법", when (link.lan) { true -> "같은 와이파이"; false -> "모바일 데이터나 다른 와이파이"; null -> "확인 중" })
                    if (kept) {
                        if (link.kept) Line(Ic.Check, "이 컴퓨터 기억", "30일 안 쓰면 지워짐", "지우기", link::forget)
                        else Line(Ic.Close, "이 컴퓨터 기억 지움", "다음에는 QR 스캔으로 연결")
                    }
                    if (link.vaultOpen) Line(Ic.Lock, LocalAppCopy.current.hiddenProject, "웹에서 열림 · 5분 동안 쓰지 않으면 잠김", "잠그기", link::lockVault)
                }
            }
            SecondaryButton(if (leaving) "보내는 중" else "연결 끊기", ::disconnect, Modifier.fillMaxWidth(), busy = leaving, alternatives = listOf("연결 끊기", "보내는 중"))
            Text("글은 휴대폰에만 저장 · 이 브라우저에는 ${if (link.kept) "연결 열쇠만 남음" else "남지 않음"}", style = Cv.type.note, color = Cv.colors.sub)
        }
    }

    @Suppress("UnusedReceiverParameter")
    @Composable
    fun BoxScope.Float() {
        val link = link ?: return
        val flusher = LocalFlusher.current
        val session = LocalAppContainer.current.session
        val confirm = LocalConfirm.current
        // 쓰던 글을 넘기고, 파일로 적히게 한다(저장은 한 줄로 차례를 지킨다).
        val settle = remember(flusher, session) { suspend { flusher.flush(); session.flush() } }
        DisposableEffect(link, settle) {
            link.settle = settle
            onDispose { if (link.settle === settle) link.settle = null }
        }
        if (leaving) LaunchedEffect(Unit) {
            settle()
            // 휴대폰이 다 받을 때까지.
            snapshotFlow { link.busy }.first { !it }
            if (!sure && (link.stuck || link.drafting)) {
                leaving = false
                val what = if (link.stuck) "휴대폰에 닿지 않은 파일 ${link.unreached}개" else "입력 칸에 쓰던 글은 휴대폰에 없음"
                confirm.ask("연결 끊기", "$what\n끊으면 사라짐", "끊기") { sure = true; leaving = true }
                return@LaunchedEffect
            }
            link.disconnect()
        }
        CvSheet(open, { open = false; leaving = false; sure = false }, title, dialogWidth = 440.dp) { Panel() }

        // 끊긴 사이의 글을 휴대폰에 옮기며 생긴 일을 한 번 알린다.
        LaunchedEffect(link.notice) {
            when (val n = link.notice) {
                is LinkNotice.Copied -> confirm.tell("휴대폰에서도 고친 글 있음", "웹에서 쓴 것은 「${n.titles.first()}」${if (n.titles.size > 1) " 외 ${n.titles.size - 1}개로" else "으로"} 따로 둠\n원래 글은 휴대폰의 것")
                is LinkNotice.Held -> confirm.tell("보내지 못한 파일 ${n.count}개", "휴대폰에 지금 보이지 않는 프로젝트의 글\n숨긴 프로젝트를 웹에 열면 보냄\n창을 닫으면 사라짐")
                null -> return@LaunchedEffect
            }
            link.noticeSeen()
        }

        // 숨긴 프로젝트를 보던 중에 잠겼으면(시간 · 휴대폰에서 · 웹에서) 한 번 알린다.
        val hidden = LocalAppCopy.current.hiddenProject
        LaunchedEffect(link.lockedNotice) {
            if (link.lockedNotice) { confirm.tell("$hidden 잠김", "휴대폰의 연결 막대에서 다시 열기"); link.lockedSeen() }
        }

        // 앱의 뿌리도 받는 자판이지만, 초점이 글칸에 있거나 아무 데도 없으면 그리로 가지 않는다.
        val nav = LocalNavigator.current
        val focus = LocalFocusManager.current
        DisposableEffect(nav, focus) {
            val keys = WebKeys.Of(
                search = { if (nav.current !is SearchKey) nav.go(SearchKey((nav.current as? ProjectKey)?.projectId)) },
                leaveField = { focus.clearFocus() },
                back = { if (nav.current !is HomeKey) nav.back() },
            )
            WebKeys.now = keys
            onDispose { if (WebKeys.now === keys) WebKeys.now = null }
        }
    }
}

/** 브라우저 창에서 바로 받는 자판. 웹 앱의 뿌리(Main)가 부른다. */
object WebKeys {
    class Of(val search: () -> Unit, val leaveField: () -> Unit, val back: () -> Unit)
    /** 이어진 동안만 있다. */
    var now: Of? = null
}

@Composable
private fun Line(icon: ImageVector, name: String, desc: String, action: String? = null, onClick: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        RowIcon(icon)
        Column(Modifier.weight(1f).padding(vertical = 8.dp).semantics(mergeDescendants = true) {}) {
            Text(name, style = Cv.type.item, color = Cv.colors.on, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(desc, style = Cv.type.caption, color = Cv.colors.sub)
        }
        if (action != null) RowAction(action, onClick)
    }
}

@Composable
internal fun rememberLinkDoor(): AppLinkDoor {
    val link = LocalWebLink.current
    return remember(link) { AppLinkDoor(link) }
}
