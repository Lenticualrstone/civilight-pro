package app.civilight.pro.feature.home.impl

import app.civilight.pro.core.ui.CvAlertDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.civilight.pro.core.designsystem.Cv
import app.civilight.pro.core.designsystem.SerifFamily
import app.civilight.pro.core.model.Block
import app.civilight.pro.core.model.BlockType
import app.civilight.pro.core.model.Category
import app.civilight.pro.core.model.WikiPage
import java.util.Calendar

/** 읽기 전용 프로젝트의 즐겨찾기를 바꾸려 할 때 안내. */
internal fun app.civilight.pro.core.ui.AppCopy.readOnlyFavorite(): String =
    say("읽기 전용이라 바꿀 수 없어요", "읽기 전용이라 바꿀 수 없다.")

// ─────────────────────────── 프로젝트 안 화면의 넓이 ───────────────────────────
/**
 * 프로젝트 안 화면은 넓은 화면에서 사이드 패널(300dp)이 늘 보여, 펼친 폴더블(~700–900dp)에서도 내용 칸이
 * 400–600dp 남짓이다. core의 WidthAware(600dp)로는 두 칸이 거의 열리지 않으므로 받은 칸 너비를 [threshold]로 자른다.
 */
@Composable
internal fun PaneWidth(
    modifier: Modifier = Modifier,
    threshold: Dp = 520.dp,
    content: @Composable BoxWithConstraintsScope.(wide: Boolean) -> Unit,
) {
    BoxWithConstraints(modifier) { content(maxWidth >= threshold) }
}

// ─────────────────────────── 알림 띠(스낵바) ───────────────────────────
/**
 * 알림 띠. Material 기본은 반대 색(inverseSurface)인데, 반대 색 띠는 장면 블록 · 사이드 패널 두 곳만 쓰므로
 * 일반 면(surfaceContainer)에 머리카락 선 없이 그린다. 동작 글자만 바이올렛.
 */
@Composable
internal fun CvSnackbarHost(state: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(state, modifier) { data ->
        Snackbar(
            snackbarData = data,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurface,
            actionColor = Cv.colors.accent,
            dismissActionContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            shape = RoundedCornerShape(14.dp),
        )
    }
}

// ─────────────────────────── 확인 대화상자 ───────────────────────────
/** 되돌릴 수 없는 일 앞에서 묻는다. [destructive]면 확인 글자를 오류 색으로. */
@Composable
internal fun ConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = true,
    /** 되돌릴 수 있는 일(가리기 · 풀기): 빨강 대신 먹으로 채운 단추(시안 13 · 3부). */
    inkButton: Boolean = false,
    lead: (@Composable () -> Unit)? = null,
) {
    CvAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            if (lead == null) Text(body)
            else androidx.compose.foundation.layout.Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) { lead(); Text(body) }
        },
        confirmButton = {
            if (inkButton) androidx.compose.material3.Button(onClick = { onConfirm(); onDismiss() }) { Text(confirmLabel) }
            else TextButton(onClick = { onConfirm(); onDismiss() }) {
                Text(confirmLabel, color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}

// ─────────────────────────── 첫 글자 표 ───────────────────────────
/**
 * 문서 앞의 첫 글자 표. 종류는 색이 아니라 모양으로 가른다:
 * 인물 = 원, 그 밖의 위키 문서 = 둥근 네모, 장 = 종이처럼 세로로 긴 네모.
 */
@Composable
internal fun Monogram(name: String, shape: MonoShape, size: Dp = 40.dp) {
    val cs = MaterialTheme.colorScheme
    val (w, s) = when (shape) {
        MonoShape.Person -> size to CircleShape
        MonoShape.Page -> size to RoundedCornerShape(10.dp)
        MonoShape.Chapter -> (size * 0.8f) to RoundedCornerShape(3.dp)
    }
    Box(
        Modifier
            .size(width = w, height = size)
            .clip(s)
            .background(cs.surfaceContainer)
            .border(1.dp, Cv.colors.hairline, s),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.trim().take(1).ifEmpty { "?" },
            style = MaterialTheme.typography.titleMedium.copy(fontFamily = SerifFamily, fontSize = (size.value * 0.4f).sp),
            color = cs.onSurfaceVariant,
        )
    }
}

internal enum class MonoShape { Person, Page, Chapter }

internal fun monoShapeOf(kind: String) = if (kind == Category.Character) MonoShape.Person else MonoShape.Page

// ─────────────────────────── 글 만들기 ───────────────────────────
/** 분류별 세는 말: 인물 12명 · 장소 6곳 · 그 밖 3개. */
internal fun countLabel(categoryId: String, n: Int): String = when (categoryId) {
    Category.Character -> "${n}명"
    Category.Place -> "${n}곳"
    else -> "${n}개"
}

/** 행 보조 글: 「12명 · 하늬, 무진, 여울…」 또는 「아직 없음」. */
internal fun categorySummary(categoryId: String, pages: List<WikiPage>): String {
    if (pages.isEmpty()) return "아직 없음"
    val names = pages.sortedByDescending { it.updatedAt }.take(3).joinToString(", ") { it.title }
    return "${countLabel(categoryId, pages.size)} · $names${if (pages.size > 3) "…" else ""}"
}

/** 블록 한 줄 미리보기. 대사면 「화자 「대사」」. */
internal fun blockSnippet(block: Block, speakerName: (String) -> String?): String {
    val text = block.text.replace('\n', ' ').trim()
    return when (block.type) {
        BlockType.Dialogue -> {
            val who = block.speaker?.let(speakerName)
            if (who.isNullOrBlank()) "「$text」" else "$who 「$text」"
        }
        else -> text
    }
}

/** 고친 때: 방금 · 오늘 23:40 · 어제 23:40 · 12월 2일 · 2025년 11월 19일. */
internal fun formatWhen(ms: Long, now: Long = System.currentTimeMillis()): String {
    if (ms <= 0) return ""
    if (now - ms in 0 until 60_000) return "방금"
    val c = Calendar.getInstance().apply { timeInMillis = ms }
    val n = Calendar.getInstance().apply { timeInMillis = now }
    val hm = "%d:%02d".format(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE))
    val sameYear = c.get(Calendar.YEAR) == n.get(Calendar.YEAR)
    val dayDiff = if (sameYear) n.get(Calendar.DAY_OF_YEAR) - c.get(Calendar.DAY_OF_YEAR) else Int.MAX_VALUE
    return when {
        dayDiff == 0 -> "오늘 $hm"
        dayDiff == 1 -> "어제 $hm"
        sameYear -> "${c.get(Calendar.MONTH) + 1}월 ${c.get(Calendar.DAY_OF_MONTH)}일"
        else -> "${c.get(Calendar.YEAR)}년 ${c.get(Calendar.MONTH) + 1}월 ${c.get(Calendar.DAY_OF_MONTH)}일"
    }
}

/** 파일 이름으로 못 쓰는 글자를 뺀다. */
internal fun safeFileName(title: String): String =
    title.replace(Regex("[\\\\/:*?\"<>|\\n\\r\\t]"), " ").trim().ifEmpty { "프로젝트" }.take(80)

/** 목적격 조사: 받침이 있으면 「을」, 없으면 「를」. */
internal fun objParticle(word: String): String {
    val last = word.trim().lastOrNull() ?: return "을(를)"
    if (last !in '가'..'힣') return "을(를)"
    return if ((last - '가') % 28 != 0) "을" else "를"
}
