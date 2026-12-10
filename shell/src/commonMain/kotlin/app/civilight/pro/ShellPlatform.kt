package app.civilight.pro

import androidx.compose.runtime.Composable
import app.civilight.pro.core.data.ProjectRepository
import app.civilight.pro.core.model.ProjectMeta

/** 밖에서 연 프로젝트 파일 하나(안드로이드: 다른 앱에서 연 .cvlt). 뿌리가 가져온 뒤 개요로 간다. */
fun interface ProjectImport {
    suspend fun run(projects: ProjectRepository): ProjectMeta
}

/** 짧은 알림 한 줄. 안드로이드: Toast. 웹: 화면 아래 알림. 두 번째 값이 참이면 길게. */
@Composable
internal expect fun rememberToaster(): (message: String, long: Boolean) -> Unit

/** 참이면 화면 캡처 · 최근 앱 미리보기를 막는다(가린 항목). 웹은 막을 수 없어 아무것도 하지 않는다. */
@Composable
internal expect fun SecureWindow(secure: Boolean)
