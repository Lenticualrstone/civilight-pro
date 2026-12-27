package app.civilight.pro.feature.settings.impl

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.brand.BookMark
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvRow
import app.civilight.pro.core.designsystem.CvSheet
import app.civilight.pro.core.designsystem.FillCard
import app.civilight.pro.core.designsystem.Ic
import app.civilight.pro.core.designsystem.LocalNotice
import app.civilight.pro.core.designsystem.RowIcon
import app.civilight.pro.core.designsystem.SecondaryButton
import app.civilight.pro.core.ui.LocalAppCopy

/** 정보: 책 표식 · 이름 · 버전, 오픈소스 라이선스로 가는 길. */
@Composable
internal fun AboutContent(onLicense: () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        BookMark(Modifier.size(64.dp))
        Column {
            Text("Civilight Pro", Modifier.semantics { heading() }, style = Cv.type.heading, color = Cv.colors.on)
            SelectionContainer { Text(rememberAppVersion(), style = Cv.type.caption, color = Cv.colors.sub) }
        }
    }
    FillCard { Column(Modifier.padding(4.dp)) { CvRow("오픈소스 라이선스", onClick = onLicense, lead = { RowIcon(Ic.Download) }, bleed = false) } }
}

/** 앱에 든 오픈소스. 누르면 저작권 표시와 전문. */
@Composable
internal fun LicenseContent() {
    val copy = LocalAppCopy.current
    val read = rememberLicenseReader()
    val notice = LocalNotice.current
    val uri = LocalUriHandler.current
    var id by rememberSaveable { mutableStateOf<String?>(null) }
    var last by rememberSaveable { mutableStateOf<String?>(null) }
    if (id != null) last = id
    Column {
        Licenses.forEachIndexed { i, x ->
            CvRow(x.name, onClick = { id = x.id }, desc = x.use(copy), trail = x.terms.label, line = i > 0)
        }
    }
    val x = Licenses.firstOrNull { it.id == last }
    CvSheet(id != null, { id = null }, x?.name.orEmpty()) {
        if (x == null) return@CvSheet
        val text by produceState<String?>(null, x.id) { value = x.terms.file?.let { read(it) }?.let(::unwrap) }
        SelectionContainer {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(x.owner, style = Cv.type.note, color = Cv.colors.on)
                if (x.terms.file != null) Text(text.orEmpty(), style = Cv.type.caption, color = Cv.colors.sub)
            }
        }
        for ((name, url) in x.links) SecondaryButton(name, { if (runCatching { uri.openUri(url) }.isFailure) notice.show("브라우저를 열 수 없음") }, Modifier.padding(top = 16.dp), Ic.Globe)
    }
}
