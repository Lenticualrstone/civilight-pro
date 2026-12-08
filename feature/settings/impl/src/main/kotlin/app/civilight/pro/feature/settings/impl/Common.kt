package app.civilight.pro.feature.settings.impl

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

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

// ─────────────────────────── 조사 ───────────────────────────
/** 「(으)로」: 받침 없음 · ㄹ받침이면 「로」, 그 밖의 받침이면 「으로」. 한글이 아니면 「로」. */
internal fun withRo(name: String): String {
    val last = name.lastOrNull() ?: return name
    val jong = if (last in '가'..'힣') (last.code - 0xAC00) % 28 else 0
    return name + if (jong == 0 || jong == 8) "로" else "으로"
}

/** 오류 문구: 한글 이유가 있으면 그대로, 없으면(영어 시스템 문구 · null) [fallback]. */
internal fun koreanReason(e: Throwable, fallback: String): String {
    val m = e.message?.trim().orEmpty()
    return if (m.isNotEmpty() && m.any { it in '가'..'힣' }) m else fallback
}

// ─────────────────────────── 오픈소스 라이선스 ───────────────────────────
private data class License(val name: String, val license: String, val note: String)

/** 앱이 쓰는 라이브러리와 각색한 자료. 정적 목록(새 의존성을 넣으면 여기에도 적는다). */
private val Licenses = listOf(
    License("AndroidX · Jetpack Compose · Material 3", "Apache License 2.0", "Google · 화면 그리기와 기본 부품"),
    License("Navigation 3 · core-splashscreen · Window · Adaptive", "Apache License 2.0", "Google · 화면 이동, 시작 화면, 접는 화면 대응"),
    License("Material Icons", "Apache License 2.0", "Google · 화면 아이콘"),
    License("kotlinx.serialization · kotlinx.coroutines", "Apache License 2.0", "JetBrains · 파일 읽고 쓰기, 백그라운드 저장"),
    License("Jetchat 샘플 (android/compose-samples)", "Apache License 2.0", "원고 편집기의 입력란을 각색"),
    License("JSON Canvas 명세", "MIT License", "Obsidian · 노드 지도 저장 형식"),
    License("Now in Android", "Apache License 2.0", "Google · 모듈 구조를 참고"),
)

@Composable
internal fun LicensesDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("오픈소스 라이선스") },
        text = {
            Column(
                Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    "Civilight Pro는 아래 오픈소스와 공개 자료를 쓰거나 각색했습니다.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Licenses.forEach { l ->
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
