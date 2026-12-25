package app.civilight.pro

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import app.civilight.pro.core.designsystem.CvBack
import app.civilight.pro.core.designsystem.CvSheet
import app.civilight.pro.core.designsystem.CvSwap
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.IconBtn
import app.civilight.pro.core.ui.LocalInPane
import app.civilight.pro.core.ui.LocalPeekLeft

/** 넓은 화면의 사이드 보기: 사이드바와 같은 칸에서 바뀐다. 종이는 움직이지 않는다. */
@Composable
internal fun PeekSide(key: NavKey?, onOpen: (NavKey) -> Unit, onClose: () -> Unit, side: @Composable () -> Unit) {
    CvSwap(key, Modifier.fillMaxSize(), align = androidx.compose.ui.Alignment.TopStart, key = { it != null }) { now ->
        if (now == null) side()
        else Column(Modifier.fillMaxSize().semantics { paneTitle = "사이드 보기" }) {
            CvBack(key != null) { onClose() }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                IconBtn(Ic.Full, "전체 페이지 보기", { onOpen(now) })
                IconBtn(Ic.Close, "닫기", onClose)
            }
            CompositionLocalProvider(LocalInPane provides true) {
                // 다른 페이지로 갈아타면 맨 위에서 다시 본다. 앞 페이지의 얼굴은 바로 제 카드로 돌아간다.
                CvSwap(now, Modifier.weight(1f).fillMaxWidth(), align = androidx.compose.ui.Alignment.TopStart) { page ->
                    CompositionLocalProvider(LocalPeekLeft provides (page != key)) {
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 8.dp, end = 8.dp, top = 16.dp, bottom = 24.dp)) { PeekContent(page) }
                    }
                }
            }
        }
    }
}

/** 접은 화면의 사이드 보기: 아래에서 올라오는 시트. */
@Composable
internal fun PeekSheet(key: NavKey?, onClose: () -> Unit) {
    // 닫히는 동안에도 보던 것이 남아 있게.
    var last by remember { mutableStateOf(key) }
    if (key != null) last = key
    CvSheet(key != null, onClose, title = "사이드 보기", titleShown = false, half = true, scrollKey = last) {
        CompositionLocalProvider(LocalInPane provides true) { CvSwap(last, Modifier.fillMaxWidth(), align = androidx.compose.ui.Alignment.TopStart) { page -> page?.let { PeekContent(it) } } }
    }
}
