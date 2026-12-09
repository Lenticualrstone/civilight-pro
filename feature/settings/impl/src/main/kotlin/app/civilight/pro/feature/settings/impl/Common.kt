package app.civilight.pro.feature.settings.impl

import app.civilight.pro.core.ui.CvAlertDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.civilight.pro.core.ui.AppCopy
import app.civilight.pro.core.ui.LocalAppCopy

// ─────────────────────────── 알림 띠(스낵바) ───────────────────────────
/**
 * 알림 띠. Material 기본은 반대 색(inverseSurface)인데, 반대 색 띠는 장면 블록 · 사이드 패널 두 곳만 쓰므로
 * 일반 면(surfaceContainer)에 그린다. 동작 글자만 바이올렛. (home 모듈의 같은 모양을 따름)
 */
@Composable
internal fun SettingsSnackbarHost(state: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(state, modifier) { data ->
        Snackbar(
            snackbarData = data,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurface,
            actionColor = MaterialTheme.colorScheme.primary,
            dismissActionContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            shape = RoundedCornerShape(14.dp),
        )
    }
}

/** 오류 문구: 한글 이유가 있으면 그대로, 없으면(영어 시스템 문구 · null) [fallback]. */
internal fun koreanReason(e: Throwable, fallback: String): String {
    val m = e.message?.trim().orEmpty()
    return if (m.isNotEmpty() && m.any { it in '가'..'힣' }) m else fallback
}

// ─────────────────────────── 오픈소스 라이선스 ───────────────────────────
private data class License(val name: String, val license: String, val note: String)

/** 앱이 쓰는 라이브러리와 각색한 자료. 정적 목록(새 의존성을 넣으면 여기에도 적는다). 이름은 용어 설정을 따른다. */
private fun licenses(copy: AppCopy) = listOf(
    License("AndroidX · Jetpack Compose · Material 3", "Apache License 2.0", "Google · 앱 화면과 기본 버튼 · 메뉴"),
    License("Navigation 3 · core-splashscreen · Window · Adaptive", "Apache License 2.0", "Google · 화면 이동, 시작 화면, 접는 화면 대응"),
    License("AndroidX Palette", "Apache License 2.0", "Google · 표지 사진에서 모래시계 색 뽑기"),
    License("Material Icons", "Apache License 2.0", "Google · 화면 아이콘"),
    License("kotlinx.serialization · kotlinx.coroutines", "Apache License 2.0", "JetBrains · 파일 저장과 불러오기"),
    License("Jetchat 샘플 (android/compose-samples)", "Apache License 2.0", "${copy.manuscript} 편집기의 입력란을 각색"),
    License("JSON Canvas 명세", "MIT License", "Obsidian · ${copy.nodes} 저장 형식"),
    License("Now in Android", "Apache License 2.0", "Google · 앱 구조를 참고"),
)

@Composable
internal fun LicensesDialog(onDismiss: () -> Unit) {
    val copy = LocalAppCopy.current
    CvAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("오픈소스 라이선스") },
        text = {
            Column(
                Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    copy.say(
                        "Civilight Pro는 아래 오픈소스와 공개 자료를 쓰거나 각색했어요.",
                        "Civilight Pro는 아래 오픈소스와 공개 자료를 쓰거나 각색했다.",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                licenses(copy).forEach { l ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(l.name, style = MaterialTheme.typography.titleSmall)
                        Text(l.license, style = MaterialTheme.typography.bodyMedium)
                        Text(l.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("닫기") } },
    )
}
