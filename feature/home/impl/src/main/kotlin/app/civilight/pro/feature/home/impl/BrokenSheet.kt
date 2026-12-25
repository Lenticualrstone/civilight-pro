package app.civilight.pro.feature.home.impl

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.data.DamagedProject
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.CvSheet
import app.civilight.pro.core.designsystem.LocalNotice
import app.civilight.pro.core.designsystem.PrimaryButton
import app.civilight.pro.core.designsystem.SecondaryButton
import app.civilight.pro.core.ui.LocalAppContainer
import app.civilight.pro.core.ui.LocalAppCopy
import app.civilight.pro.core.ui.LocalShell
import app.civilight.pro.core.ui.gwaWa
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** 열 수 없는 프로젝트를 눌렀을 때: 읽히는 만큼 사본으로 열거나 원본을 내보낸다. 원본은 그대로 남는다. */
@Composable
internal fun BrokenSheet(project: DamagedProject?, door: ProjectDoor, onDismiss: () -> Unit) {
    val app = LocalAppContainer.current
    val copy = LocalAppCopy.current
    val shell = LocalShell.current
    val notice = LocalNotice.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var last by remember { mutableStateOf<DamagedProject?>(null) }
    if (project != null) last = project
    val title = last?.title?.takeIf { it.isNotBlank() }
    CvSheet(project != null, { if (!busy) onDismiss() }, if (title == null) "${copy.project} 열 수 없음" else "「$title」 열 수 없음") {
        Text("${copy.project} 정보 파일이 손상됨 · ${copy.manuscript.gwaWa()} 페이지는 남아 있음", style = Cv.type.note, color = Cv.colors.sub)
        Column(Modifier.fillMaxWidth().padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton("읽히는 부분만 사본으로 열기", {
                val id = last?.id
                if (id != null && !busy) {
                    busy = true
                    scope.launch {
                        try {
                            val made = app.projects.openReadable(id)
                            onDismiss(); shell.openProject(made.id)
                        } catch (e: CancellationException) { throw e } catch (e: Exception) {
                            notice.show(if (app.webEdit.active.value != null) WEB_LOCKED else "읽히는 부분을 찾지 못함 · 원본 파일 내보내기")
                        } finally { busy = false }
                    }
                }
            }, Modifier.fillMaxWidth(), busy = busy)
            SecondaryButton("원본 파일 내보내기", { last?.let { door.exporter.raw(it.id, title ?: copy.project) } }, Modifier.fillMaxWidth(), busy = last?.let { door.exporter.busy(it.id) } == true, busyText = "내보내는 중")
        }
    }
}
